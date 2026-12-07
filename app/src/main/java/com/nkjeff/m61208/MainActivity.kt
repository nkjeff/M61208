package com.nkjeff.m61208

import android.Manifest
import android.app.Activity
import android.content.ActivityNotFoundException
import android.content.ContentUris
import android.content.Intent
import android.content.pm.PackageManager
import android.database.Cursor
import android.graphics.Bitmap
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.provider.MediaStore
import android.util.Size
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.view.WindowManager
import android.widget.FrameLayout
import android.widget.GridLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast
import java.util.Locale
import java.util.concurrent.Executors
import kotlin.math.max

class MainActivity : Activity() {

    private enum class MediaKind {
        PHOTO, SCREENSHOT, VIDEO, RECORDING
    }

    private data class MediaItem(
        val uri: Uri,
        val kind: MediaKind,
        val dateAdded: Long,
        val size: Long,
        val mimeType: String
    )

    private val worker = Executors.newFixedThreadPool(3)
    private val mainHandler = Handler(Looper.getMainLooper())
    private val selectedKinds = linkedSetOf(
        MediaKind.PHOTO,
        MediaKind.SCREENSHOT,
        MediaKind.VIDEO,
        MediaKind.RECORDING
    )

    private var allMedia: List<MediaItem> = emptyList()
    private var columnCount = 5
    private var sortBySize = false

    private lateinit var mediaGrid: GridLayout
    private lateinit var categoryCells: Map<MediaKind, TextView>
    private lateinit var columnCell: TextView
    private lateinit var sortCell: TextView

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        configureSystemBars()
        buildScreen()

        if (hasMediaPermission()) {
            loadMedia()
        } else {
            requestPermissions(requiredPermissions(), REQUEST_MEDIA_PERMISSION)
        }
    }

    private fun configureSystemBars() {
        window.addFlags(WindowManager.LayoutParams.FLAG_DRAWS_SYSTEM_BAR_BACKGROUNDS)
        window.statusBarColor = Color.TRANSPARENT
        window.navigationBarColor = Color.BLACK
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            window.isNavigationBarContrastEnforced = false
        }
        @Suppress("DEPRECATION")
        window.decorView.systemUiVisibility =
            View.SYSTEM_UI_FLAG_LAYOUT_STABLE or View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN
    }

    private fun buildScreen() {
        val root = FrameLayout(this).apply {
            setBackgroundColor(Color.BLACK)
        }

        val scroll = ScrollView(this).apply {
            isFillViewport = false
            clipToPadding = false
            overScrollMode = View.OVER_SCROLL_NEVER
            setBackgroundColor(Color.BLACK)
        }

        mediaGrid = GridLayout(this).apply {
            columnCount = this@MainActivity.columnCount
            setBackgroundColor(Color.BLACK)
            useDefaultMargins = false
            alignmentMode = GridLayout.ALIGN_BOUNDS
        }
        scroll.addView(
            mediaGrid,
            ScrollView.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
            )
        )
        root.addView(
            scroll,
            FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT
            )
        )

        val overlay = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER
        }

        val categoryRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER
        }

        val cellMap = linkedMapOf<MediaKind, TextView>()
        val categoryLabels = listOf(
            MediaKind.PHOTO to "图",
            MediaKind.SCREENSHOT to "截",
            MediaKind.VIDEO to "视",
            MediaKind.RECORDING to "录"
        )
        categoryLabels.forEach { (kind, label) ->
            val cell = createCell(label)
            cell.setOnClickListener {
                if (selectedKinds.contains(kind)) {
                    selectedKinds.remove(kind)
                } else {
                    selectedKinds.add(kind)
                }
                refreshControls()
                renderMediaGrid()
            }
            categoryRow.addView(cell, weightedCellParams(CELL_HEIGHT_DP))
            cellMap[kind] = cell
        }
        categoryCells = cellMap
        overlay.addView(categoryRow, fullWidthRowParams())

        val actionRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER
        }

        val refreshCell = createCell("刷").apply {
            setOnClickListener { loadMedia() }
        }
        actionRow.addView(refreshCell, weightedCellParams(CELL_HEIGHT_DP))

        columnCell = createCell("五").apply {
            setOnClickListener {
                columnCount = if (columnCount == 5) 10 else 5
                refreshControls()
                renderMediaGrid()
            }
        }
        actionRow.addView(columnCell, weightedCellParams(CELL_HEIGHT_DP))

        sortCell = createCell("新").apply {
            setOnClickListener {
                sortBySize = !sortBySize
                refreshControls()
                renderMediaGrid()
            }
        }
        actionRow.addView(sortCell, weightedCellParams(CELL_HEIGHT_DP))

        val rowGap = View(this).apply {
            setBackgroundColor(Color.TRANSPARENT)
        }
        overlay.addView(
            rowGap,
            LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                dp(5)
            )
        )
        overlay.addView(actionRow, fullWidthRowParams())

        root.addView(
            overlay,
            FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT,
                Gravity.CENTER
            )
        )

        setContentView(root)
        refreshControls()
    }

    private fun createCell(label: String): TextView {
        return TextView(this).apply {
            text = label
            gravity = Gravity.CENTER
            textSize = 19f
            includeFontPadding = false
            setTypeface(Typeface.DEFAULT, Typeface.BOLD)
            setTextColor(Color.WHITE)
            background = cellBackground(selected = false)
            isClickable = true
            isFocusable = true
        }
    }

    private fun cellBackground(selected: Boolean): GradientDrawable {
        return GradientDrawable().apply {
            shape = GradientDrawable.RECTANGLE
            setColor(
                if (selected) Color.argb(220, 255, 255, 255)
                else Color.argb(172, 0, 0, 0)
            )
        }
    }

    private fun refreshControls() {
        categoryCells.forEach { (kind, cell) ->
            val selected = selectedKinds.contains(kind)
            cell.setTextColor(if (selected) Color.BLACK else Color.WHITE)
            cell.background = cellBackground(selected)
        }
        columnCell.text = if (columnCount == 5) "五" else "十"
        sortCell.text = if (sortBySize) "大" else "新"
    }

    private fun fullWidthRowParams() = LinearLayout.LayoutParams(
        ViewGroup.LayoutParams.MATCH_PARENT,
        ViewGroup.LayoutParams.WRAP_CONTENT
    )

    private fun weightedCellParams(heightDp: Int) = LinearLayout.LayoutParams(
        0,
        dp(heightDp),
        1f
    ).apply {
        marginStart = dp(1)
        marginEnd = dp(1)
    }

    private fun dp(value: Int): Int =
        (value * resources.displayMetrics.density + 0.5f).toInt()

    private fun requiredPermissions(): Array<String> {
        return when {
            Build.VERSION.SDK_INT >= 34 -> arrayOf(
                Manifest.permission.READ_MEDIA_IMAGES,
                Manifest.permission.READ_MEDIA_VIDEO,
                Manifest.permission.READ_MEDIA_VISUAL_USER_SELECTED
            )
            Build.VERSION.SDK_INT >= 33 -> arrayOf(
                Manifest.permission.READ_MEDIA_IMAGES,
                Manifest.permission.READ_MEDIA_VIDEO
            )
            else -> arrayOf(Manifest.permission.READ_EXTERNAL_STORAGE)
        }
    }

    private fun hasMediaPermission(): Boolean {
        val permissions = when {
            Build.VERSION.SDK_INT >= 34 -> listOf(
                Manifest.permission.READ_MEDIA_IMAGES,
                Manifest.permission.READ_MEDIA_VIDEO,
                Manifest.permission.READ_MEDIA_VISUAL_USER_SELECTED
            )
            Build.VERSION.SDK_INT >= 33 -> listOf(
                Manifest.permission.READ_MEDIA_IMAGES,
                Manifest.permission.READ_MEDIA_VIDEO
            )
            else -> listOf(Manifest.permission.READ_EXTERNAL_STORAGE)
        }
        return permissions.any {
            checkSelfPermission(it) == PackageManager.PERMISSION_GRANTED
        }
    }

    @Deprecated("Deprecated by Android; retained for compatibility with API 26–32.")
    override fun onRequestPermissionsResult(
        requestCode: Int,
        permissions: Array<out String>,
        grantResults: IntArray
    ) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults)
        if (requestCode == REQUEST_MEDIA_PERMISSION && hasMediaPermission()) {
            loadMedia()
        }
    }

    private fun loadMedia() {
        if (!hasMediaPermission()) {
            requestPermissions(requiredPermissions(), REQUEST_MEDIA_PERMISSION)
            return
        }

        worker.execute {
            val result = ArrayList<MediaItem>()
            result += queryCollection(
                MediaStore.Images.Media.EXTERNAL_CONTENT_URI,
                isImage = true
            )
            result += queryCollection(
                MediaStore.Video.Media.EXTERNAL_CONTENT_URI,
                isImage = false
            )

            mainHandler.post {
                allMedia = result
                renderMediaGrid()
            }
        }
    }

    private fun queryCollection(collection: Uri, isImage: Boolean): List<MediaItem> {
        val result = ArrayList<MediaItem>()
        val projection = buildList {
            add(MediaStore.MediaColumns._ID)
            add(MediaStore.MediaColumns.DISPLAY_NAME)
            add(MediaStore.MediaColumns.DATE_ADDED)
            add(MediaStore.MediaColumns.SIZE)
            if (Build.VERSION.SDK_INT >= 29) {
                add(MediaStore.MediaColumns.RELATIVE_PATH)
            } else {
                add(MediaStore.MediaColumns.DATA)
            }
        }.toTypedArray()

        try {
            contentResolver.query(
                collection,
                projection,
                null,
                null,
                "${MediaStore.MediaColumns.DATE_ADDED} DESC"
            )?.use { cursor ->
                val idColumn = cursor.getColumnIndex(MediaStore.MediaColumns._ID)
                val nameColumn = cursor.getColumnIndex(MediaStore.MediaColumns.DISPLAY_NAME)
                val dateColumn = cursor.getColumnIndex(MediaStore.MediaColumns.DATE_ADDED)
                val sizeColumn = cursor.getColumnIndex(MediaStore.MediaColumns.SIZE)
                val pathColumn = cursor.getColumnIndex(
                    if (Build.VERSION.SDK_INT >= 29) {
                        MediaStore.MediaColumns.RELATIVE_PATH
                    } else {
                        MediaStore.MediaColumns.DATA
                    }
                )

                while (cursor.moveToNext()) {
                    if (idColumn < 0) continue
                    val id = cursor.getLong(idColumn)
                    val name = if (nameColumn >= 0) cursor.getString(nameColumn).orEmpty() else ""
                    val path = if (pathColumn >= 0) cursor.getString(pathColumn).orEmpty() else ""
                    val kind = classifyMedia(name, path, isImage)
                    val uri = ContentUris.withAppendedId(collection, id)
                    val mime = contentResolver.getType(uri)
                        ?: if (isImage) "image/*" else "video/*"

                    result += MediaItem(
                        uri = uri,
                        kind = kind,
                        dateAdded = if (dateColumn >= 0) cursor.getLong(dateColumn) else 0L,
                        size = if (sizeColumn >= 0) cursor.getLong(sizeColumn) else 0L,
                        mimeType = mime
                    )
                }
            }
        } catch (_: SecurityException) {
            // Android 14+ may grant access to only one media category or selected items.
        } catch (_: IllegalArgumentException) {
            // A vendor MediaStore provider may omit an optional column.
        }

        return result
    }

    private fun classifyMedia(name: String, path: String, isImage: Boolean): MediaKind {
        val file = name.lowercase(Locale.ROOT)
        val folder = path.lowercase(Locale.ROOT)

        if (isImage) {
            val screenshot = file.contains("screenshot") ||
                file.contains("screen_shot") ||
                file.contains("截屏") ||
                file.contains("屏幕截图") ||
                folder.contains("screenshots") ||
                folder.contains("截屏")
            return if (screenshot) MediaKind.SCREENSHOT else MediaKind.PHOTO
        }

        val recording = file.startsWith("record_") ||
            file.contains("screenrecord") ||
            file.contains("screen_record") ||
            file.contains("screen-record") ||
            file.contains("screen recording") ||
            folder.contains("screenrecord") ||
            folder.contains("screen recording")
        return if (recording) MediaKind.RECORDING else MediaKind.VIDEO
    }

    private fun renderMediaGrid() {
        if (!::mediaGrid.isInitialized) return

        val visible = allMedia
            .filter { selectedKinds.isEmpty() || selectedKinds.contains(it.kind) }
            .sortedWith(
                if (sortBySize) {
                    compareByDescending<MediaItem> { it.size }
                        .thenByDescending { it.dateAdded }
                } else {
                    compareByDescending<MediaItem> { it.dateAdded }
                        .thenByDescending { it.size }
                }
            )

        mediaGrid.removeAllViews()
        mediaGrid.columnCount = columnCount

        val gap = dp(1)
        val screenWidth = resources.displayMetrics.widthPixels
        val tileWidth = max(1, (screenWidth - gap * (columnCount + 1)) / columnCount)
        val tileHeight = max(1, tileWidth * 16 / 9)

        visible.forEach { item ->
            val tile = FrameLayout(this).apply {
                setBackgroundColor(Color.BLACK)
                clipToOutline = true
            }

            val image = ImageView(this).apply {
                scaleType = ImageView.ScaleType.CENTER_CROP
                setBackgroundColor(Color.BLACK)
                tag = item.uri.toString()
                contentDescription = null
            }
            tile.addView(
                image,
                FrameLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT,
                    ViewGroup.LayoutParams.MATCH_PARENT
                )
            )
            tile.setOnClickListener { openMedia(item) }

            val params = GridLayout.LayoutParams(
                GridLayout.spec(GridLayout.UNDEFINED),
                GridLayout.spec(GridLayout.UNDEFINED, 1f)
            ).apply {
                width = 0
                height = tileHeight
                setMargins(gap, gap, gap, gap)
            }
            mediaGrid.addView(tile, params)
            loadThumbnail(item, image)
        }
    }

    private fun loadThumbnail(item: MediaItem, target: ImageView) {
        worker.execute {
            val bitmap: Bitmap? = try {
                if (Build.VERSION.SDK_INT >= 29) {
                    contentResolver.loadThumbnail(item.uri, Size(360, 640), null)
                } else {
                    @Suppress("DEPRECATION")
                    if (item.kind == MediaKind.VIDEO || item.kind == MediaKind.RECORDING) {
                        MediaStore.Video.Thumbnails.getThumbnail(
                            contentResolver,
                            ContentUris.parseId(item.uri),
                            MediaStore.Video.Thumbnails.MINI_KIND,
                            null
                        )
                    } else {
                        MediaStore.Images.Thumbnails.getThumbnail(
                            contentResolver,
                            ContentUris.parseId(item.uri),
                            MediaStore.Images.Thumbnails.MINI_KIND,
                            null
                        )
                    }
                }
            } catch (_: Exception) {
                null
            }

            if (bitmap != null) {
                mainHandler.post {
                    if (target.tag == item.uri.toString()) {
                        target.setImageBitmap(bitmap)
                    } else {
                        bitmap.recycle()
                    }
                }
            }
        }
    }

    private fun openMedia(item: MediaItem) {
        val intent = Intent(Intent.ACTION_VIEW).apply {
            setDataAndType(item.uri, item.mimeType)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        try {
            startActivity(intent)
        } catch (_: ActivityNotFoundException) {
            val fallback = Intent(Intent.ACTION_VIEW).apply {
                setDataAndType(
                    item.uri,
                    if (item.kind == MediaKind.VIDEO || item.kind == MediaKind.RECORDING) {
                        "video/*"
                    } else {
                        "image/*"
                    }
                )
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
            try {
                startActivity(fallback)
            } catch (_: ActivityNotFoundException) {
                Toast.makeText(this, "没有可打开此媒体的应用", Toast.LENGTH_SHORT).show()
            }
        }
    }

    override fun onDestroy() {
        worker.shutdown()
        super.onDestroy()
    }

    companion object {
        private const val REQUEST_MEDIA_PERMISSION = 1001
        private const val CELL_HEIGHT_DP = 52
    }
}
