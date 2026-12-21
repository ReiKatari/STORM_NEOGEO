package com.stormneogeo.emulator.utils

import android.content.Context
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.os.storage.StorageManager
import android.provider.DocumentsContract
import java.io.File

enum class StorageVolumeKind {
    INTERNAL,
    MICRO_SD,
    USB_OTG,
}

data class StorageVolumeDescriptor(
    val kind: StorageVolumeKind,
    val label: String,
    val path: String?,
    val uuid: String?,
    val rootTreeUri: Uri?,
)

object RemovableStorageHelper {

    private val pathCache = mutableMapOf<String, String?>()
    private var scanned = false

    private fun scanVolumes(context: Context) {
        if (scanned) {
            return
        }

        val storageManager = context.getSystemService(Context.STORAGE_SERVICE) as? StorageManager
            ?: return

        for (volume in storageManager.storageVolumes) {
            if (!volume.isRemovable) {
                continue
            }

            val uuid = volume.uuid ?: continue
            val dir = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                volume.directory
            } else {
                runCatching {
                    val m = volume.javaClass.getMethod("getPathFile")
                    m.invoke(volume) as? File
                }.getOrNull()
            } ?: continue

            pathCache[uuid.uppercase()] = dir.absolutePath
        }

        scanned = true
    }

    fun getRemovableStoragePath(context: Context, idString: String): String? {
        val key = idString.uppercase()
        if (key == "PRIMARY") {
            return Environment.getExternalStorageDirectory()?.absolutePath ?: "/storage/emulated/0"
        }

        if (!scanned || !pathCache.containsKey(key)) {
            scanned = false
            scanVolumes(context)
        }

        return pathCache[key]
    }

    fun getReadableVolumeRoots(context: Context): List<File> {
        val result = mutableListOf<File>()
        val seen = HashSet<String>()
        for (vol in listStorageVolumes(context)) {
            if (vol.kind == StorageVolumeKind.INTERNAL) continue
            val p = vol.path ?: continue
            val dir = File(p)
            if (dir.isDirectory && dir.canRead()) {
                val canonical = runCatching { dir.canonicalPath }.getOrDefault(dir.absolutePath)
                if (seen.add(canonical)) {
                    result.add(dir)
                }
            }
        }
        return result
    }

    fun listStorageVolumes(context: Context): List<StorageVolumeDescriptor> {
        val storageManager = context.getSystemService(Context.STORAGE_SERVICE) as? StorageManager
        val result = mutableListOf<StorageVolumeDescriptor>()
        val internalDir = Environment.getExternalStorageDirectory()
        val primaryUri: Uri? = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            runCatching {
                val intent = storageManager?.primaryStorageVolume?.createOpenDocumentTreeIntent()
                @Suppress("DEPRECATION")
                intent?.getParcelableExtra<Uri>(DocumentsContract.EXTRA_INITIAL_URI)
            }.getOrNull()
        } else {
            DocumentsContract.buildTreeDocumentUri(
                "com.android.externalstorage.documents",
                "primary:",
            )
        }
        result += StorageVolumeDescriptor(
            kind = StorageVolumeKind.INTERNAL,
            label = "Internal Storage",
            path = internalDir?.absolutePath,
            uuid = "primary",
            rootTreeUri = primaryUri,
        )

        if (storageManager != null) {
            for (volume in storageManager.storageVolumes) {
                if (!volume.isRemovable) continue
                val state = volume.state
                if (state != Environment.MEDIA_MOUNTED && state != Environment.MEDIA_MOUNTED_READ_ONLY) {
                    continue
                }
                val uuid = volume.uuid ?: continue
                val dir = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                    volume.directory
                } else {
                    runCatching {
                        val m = volume.javaClass.getMethod("getPathFile")
                        m.invoke(volume) as? File
                    }.getOrNull()
                }
                val desc = volume.getDescription(context).orEmpty()
                val lower = "$desc ${dir?.absolutePath.orEmpty()}".lowercase()
                val kind = if (lower.contains("usb") || lower.contains("otg")) {
                    StorageVolumeKind.USB_OTG
                } else {
                    StorageVolumeKind.MICRO_SD
                }
                val treeUri: Uri? = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    runCatching {
                        val intent = volume.createOpenDocumentTreeIntent()
                        @Suppress("DEPRECATION")
                        intent.getParcelableExtra<Uri>(DocumentsContract.EXTRA_INITIAL_URI)
                    }.getOrNull()
                } else {
                    DocumentsContract.buildTreeDocumentUri(
                        "com.android.externalstorage.documents",
                        "$uuid:",
                    )
                }
                result += StorageVolumeDescriptor(
                    kind = kind,
                    label = desc.ifBlank { if (kind == StorageVolumeKind.USB_OTG) "USB OTG" else "MicroSD" },
                    path = dir?.absolutePath,
                    uuid = uuid,
                    rootTreeUri = treeUri,
                )
            }
        }
        return result
    }
}
