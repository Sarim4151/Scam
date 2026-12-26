package com.hinnka.mycamera.ui.gallery

import android.content.Context
import java.io.File
import java.security.MessageDigest

/**
 * Lightweight, app-private PIN-locked photo vault (`filesDir/private_vault/`).
 * Stores only a salted SHA-256 hash of the user's PIN (never plaintext).
 */
object PrivateVaultHelper {
    private const val PREFS = "scam_private_vault"
    private const val KEY_PIN_HASH = "pin_hash"
    private const val SALT = "scam_vault_v1_"

    fun hasPin(context: Context): Boolean =
        !context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .getString(KEY_PIN_HASH, null)
            .isNullOrBlank()

    fun setPin(context: Context, pin: String): Boolean {
        val clean = pin.trim()
        if (clean.length < 4) return false
        context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .edit()
            .putString(KEY_PIN_HASH, hash(clean))
            .apply()
        return true
    }

    fun verifyPin(context: Context, pin: String): Boolean {
        val saved = context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .getString(KEY_PIN_HASH, null) ?: return false
        return saved == hash(pin.trim())
    }

    fun vaultDir(context: Context): File =
        File(context.applicationContext.filesDir, "private_vault").apply { mkdirs() }

    fun lockCopy(context: Context, sourceFile: File): File? {
        if (!sourceFile.exists() || sourceFile.length() <= 0L) return null
        return runCatching {
            val dst = File(vaultDir(context), "locked_${System.currentTimeMillis()}_${sourceFile.name}")
            sourceFile.copyTo(dst, overwrite = true)
            dst
        }.getOrNull()
    }

    fun listLocked(context: Context): List<File> =
        vaultDir(context).listFiles()?.filter { it.isFile && it.length() > 0L }?.sortedByDescending { it.lastModified() }.orEmpty()

    private fun hash(pin: String): String {
        val md = MessageDigest.getInstance("SHA-256")
        return md.digest((SALT + pin).toByteArray(Charsets.UTF_8))
            .joinToString("") { "%02x".format(it) }
    }
}
