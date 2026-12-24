package io.github.janhurn9400.liquidy.ui.home

import android.content.ComponentName
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.RectF
import android.os.Process
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.graphics.asImageBitmap
import io.github.janhurn9400.liquidy.data.AppEntry
import io.github.janhurn9400.liquidy.data.SavedFolder
import io.github.janhurn9400.liquidy.design.DesignTokens

/** A folder inside a folder (Tweaks), drawn as an icon: a pale plate with the mini grid on it. */
fun folderTile(id: String, folder: SavedFolder, apps: Map<String, AppEntry>): AppEntry {
    val px = DesignTokens.SUBFOLDER_TILE_PX
    val bitmap = Bitmap.createBitmap(px, px, Bitmap.Config.ARGB_8888)
    val canvas = Canvas(bitmap)
    val pt = px / DesignTokens.iconSize.value
    val corner = DesignTokens.iconCorner.value * pt
    val plate = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = android.graphics.Color.argb(DesignTokens.SUBFOLDER_PLATE, 255, 255, 255) }
    canvas.drawRoundRect(RectF(0f, 0f, px.toFloat(), px.toFloat()), corner, corner, plate)
    val k = DesignTokens.folderMiniScale
    val mini = DesignTokens.folderMiniSize.value * pt * k
    val paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
    folder.apps.mapNotNull { apps[it] }.take(DesignTokens.FOLDER_COLUMNS * DesignTokens.FOLDER_ROWS).forEachIndexed { i, app ->
        val x = (DesignTokens.folderMiniInset.value + DesignTokens.folderMiniPitch.value * (i % DesignTokens.FOLDER_COLUMNS)) * pt * k
        val y = (DesignTokens.folderMiniInset.value + DesignTokens.folderMiniPitch.value * (i / DesignTokens.FOLDER_COLUMNS)) * pt * k
        val source = app.icon.asAndroidBitmap().let {
            // a GPU (hardware) bitmap can't be drawn on a software canvas
            if (it.config == Bitmap.Config.HARDWARE) it.copy(Bitmap.Config.ARGB_8888, false) else it
        }
        canvas.drawBitmap(source, null, RectF(x, y, x + mini, y + mini), paint)
    }
    return AppEntry(id, folder.name, ComponentName("liquidy.folder", id), Process.myUserHandle(), bitmap.asImageBitmap())
}
