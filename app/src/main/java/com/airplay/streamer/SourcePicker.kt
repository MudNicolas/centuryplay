package com.airplay.streamer

import android.content.ComponentName
import android.content.Intent
import android.content.pm.ApplicationInfo
import android.media.session.MediaSessionManager
import android.view.WindowManager
import android.widget.EditText
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import androidx.core.widget.doAfterTextChanged
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import com.airplay.streamer.service.AudioCaptureService
import com.airplay.streamer.service.NotificationListener
import com.airplay.streamer.service.StreamController
import com.airplay.streamer.util.Prefs
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private data class Source(val pkg: String, val label: String, val media: Boolean) {
    override fun toString() = label
}

internal fun AppCompatActivity.changeSource(pkg: String?, onChanged: () -> Unit) {
    if (pkg != null && !StreamController.shizukuCaptureAvailable(this)) {
        Toast.makeText(this, R.string.source_unavailable, Toast.LENGTH_LONG).show()
        return
    }
    val service = AudioCaptureService.instance
    if (service == null) Prefs(this).sourcePackage = pkg
    else if (!service.selectSource(pkg)) {
        Toast.makeText(this, R.string.source_busy, Toast.LENGTH_SHORT).show()
        return
    }
    onChanged()
}

internal fun AppCompatActivity.chooseSource(onChanged: () -> Unit) = lifecycleScope.launch {
    val prefs = Prefs(this@chooseSource)
    val selected = prefs.sourcePackage
    val added = prefs.extraMediaApps
    val hidden = prefs.hiddenMediaApps
    val apps = withContext(Dispatchers.IO) {
        val active = runCatching {
            getSystemService(MediaSessionManager::class.java)
                .getActiveSessions(ComponentName(this@chooseSource, NotificationListener::class.java))
                .map { it.packageName }.toSet()
        }.getOrDefault(emptySet())
        val launcher = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
        packageManager.queryIntentActivities(launcher, 0)
            .map { it.activityInfo.applicationInfo }
            .distinctBy { it.packageName }
            .filter { it.packageName != packageName && it.enabled }
            .map {
                val pkg = it.packageName
                val label = it.loadLabel(packageManager).toString()
                // File viewers and media sessions are common even in non-media apps.
                val category = it.category == ApplicationInfo.CATEGORY_AUDIO || it.category == ApplicationInfo.CATEGORY_VIDEO
                val media = MediaAppNames.listed(pkg in hidden, pkg in added, MediaAppNames.matches(pkg, label, category))
                Source(pkg, label, media)
            }
            .sortedWith(compareByDescending<Source> { it.pkg == selected }
                .thenByDescending { it.pkg in active }.thenBy { it.label.lowercase() })
    }
    if (!lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED)) return@launch
    showSources(apps, selected, manual = false, onChanged)
}

private fun AppCompatActivity.showSources(
    apps: List<Source>, selected: String?, manual: Boolean, onChanged: () -> Unit
) {
    val sources = if (manual) apps.filterNot { it.media } else apps.filter { it.media }
    val add = Source("", getString(R.string.source_add), false)
    fun entries(query: String): List<Source> {
        val matches = sources.filter { it.label.contains(query, true) || it.pkg.contains(query, true) }
        return if (!manual && apps.any { !it.media }) matches + add else matches
    }
    fun dp(value: Int) = (value * resources.displayMetrics.density).toInt()
    val rows = object : android.widget.ArrayAdapter<Source>(this,
        android.R.layout.simple_list_item_single_choice, entries("").toMutableList()) {
        override fun getView(position: Int, convertView: android.view.View?, parent: android.view.ViewGroup): android.view.View {
            if (getItem(position) === add) return TextView(context).apply {
                text = "+  ${add.label}"
                setPadding(dp(24), dp(16), dp(24), dp(16))
                setTextAppearance(com.google.android.material.R.style.TextAppearance_Material3_TitleMedium)
                setTextColor(com.google.android.material.color.MaterialColors.getColor(this, com.google.android.material.R.attr.colorPrimary))
            }
            return super.getView(position, convertView as? android.widget.CheckedTextView, parent)
        }
    }
    val search = EditText(this).apply {
        setHint(R.string.source_search)
        isSingleLine = true
    }
    val header = android.widget.LinearLayout(this).apply {
        orientation = android.widget.LinearLayout.VERTICAL
        setPadding(dp(24), dp(20), dp(24), dp(4))
        addView(TextView(context).apply {
            setTextAppearance(com.google.android.material.R.style.TextAppearance_Material3_TitleLarge)
            setText(if (manual) R.string.source_add else R.string.source_title)
        })
        addView(TextView(context).apply {
            setPadding(0, dp(8), 0, dp(4))
            setText(when {
                AudioCaptureService.state.value.capturing -> R.string.source_switch
                manual -> R.string.source_manual_hint
                else -> R.string.source_hint
            })
        })
        addView(search)
    }
    val dialog = MaterialAlertDialogBuilder(this)
        .setCustomTitle(header)
        .setSingleChoiceItems(rows, sources.indexOfFirst { it.pkg == selected }) { d, index ->
            val item = rows.getItem(index) ?: return@setSingleChoiceItems
            d.dismiss()
            if (item === add) {
                showSources(apps, selected, manual = true, onChanged)
            } else if (item.pkg == selected) {
                if (manual) Prefs(this).rememberMediaApp(item.pkg)
            } else {
                changeSource(item.pkg) {
                    if (manual) Prefs(this).rememberMediaApp(item.pkg)
                    onChanged()
                }
            }
        }
        .apply {
            if (!manual && sources.isNotEmpty()) {
                setNeutralButton(R.string.source_remove) { _, _ ->
                    val removed = mutableSetOf<String>()
                    val labels = sources.map { it.label }.toTypedArray()
                    MaterialAlertDialogBuilder(this@showSources)
                        .setTitle(R.string.source_remove)
                        .setMultiChoiceItems(labels, null as BooleanArray?) { _, i, checked ->
                            if (checked) removed.add(sources[i].pkg) else removed.remove(sources[i].pkg)
                        }
                        .setNegativeButton(android.R.string.cancel) { _, _ -> chooseSource(onChanged) }
                        .setPositiveButton(R.string.source_remove) { _, _ ->
                            if (removed.isNotEmpty()) {
                                Prefs(this@showSources).hideMediaApps(removed)
                                if (selected in removed) Toast.makeText(this@showSources,
                                    R.string.source_kept, Toast.LENGTH_LONG).show()
                            }
                            chooseSource(onChanged)
                        }.show()
                }
            }
        }
        .setNegativeButton(android.R.string.cancel, null)
        .show()
    dialog.window?.clearFlags(WindowManager.LayoutParams.FLAG_ALT_FOCUSABLE_IM)
    search.doAfterTextChanged {
        val query = it.toString().trim()
        val shown = entries(query)
        rows.clear()
        rows.addAll(shown)
        dialog.listView.clearChoices()
        val checked = shown.indexOfFirst { app -> app.pkg == selected }
        if (checked >= 0) dialog.listView.setItemChecked(checked, true)
        dialog.listView.setSelection(0)
    }
}
