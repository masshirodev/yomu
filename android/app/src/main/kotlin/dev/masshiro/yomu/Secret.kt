package dev.masshiro.yomu

import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import java.security.GeneralSecurityException
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

/** Seals yomu's token with a key that never leaves the phone's own keystore. */
object Secret {
	fun seal(text: String): String {
		val cipher = Cipher.getInstance(HOW).apply { init(Cipher.ENCRYPT_MODE, key()) }
		return listOf(cipher.iv, cipher.doFinal(text.toByteArray())).joinToString(" ") { Base64.encodeToString(it, Base64.NO_WRAP) }
	}

	/** Null when it can't be opened: the phone dropped the key, and the token has to be given again. */
	fun open(sealed: String): String? =
		try {
			val (start, text) = sealed.split(' ').map { Base64.decode(it, Base64.NO_WRAP) }
			val cipher = Cipher.getInstance(HOW).apply { init(Cipher.DECRYPT_MODE, key(), GCMParameterSpec(128, start)) }
			String(cipher.doFinal(text))
		} catch (_: GeneralSecurityException) {
			null
		}

	private fun key(): SecretKey {
		val store = KeyStore.getInstance(STORE).apply { load(null) }
		(store.getKey(NAME, null) as SecretKey?)?.let { return it }
		return KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, STORE).apply {
			init(
				KeyGenParameterSpec.Builder(NAME, KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT)
					.setBlockModes(KeyProperties.BLOCK_MODE_GCM)
					.setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
					.build(),
			)
		}.generateKey()
	}

	private const val STORE = "AndroidKeyStore"
	private const val NAME = "yomu-token"
	private const val HOW = "AES/GCM/NoPadding"
}
