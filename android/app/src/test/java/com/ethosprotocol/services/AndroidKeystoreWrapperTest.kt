package com.ethosprotocol.services

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import java.security.KeyStore
import java.security.Provider
import java.security.SecureRandom
import java.security.Security
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

/**
 * JVM unit tests for [AndroidKeystoreWrapper].
 *
 * The production class talks to the AndroidKeyStore provider, which is not available on a plain
 * JVM. These tests install a minimal in-memory JCE provider that exposes a "AndroidKeyStore"
 * KeyStore backed by a map and a KeyGenerator that produces AES keys, so the real wrap/unwrap
 * logic (12-byte IV prefix, AES/GCM with a 128-bit tag, alias reuse) is exercised end to end.
 */
class AndroidKeystoreWrapperTest {

    private lateinit var keyStore: FakeAndroidKeyStore

    @Before
    fun setUp() {
        keyStore = FakeAndroidKeyStore()
        FakeAndroidKeyStoreProvider.install(keyStore)
    }

    @Test
    fun `wrap then unwrap returns the original bytes`() {
        val wrapper = AndroidKeystoreWrapper()
        val plaintext = "pending-action-db-key-0123456789".toByteArray()

        val wrapped = wrapper.wrap(plaintext, ALIAS)

        assertNotNull(wrapped)
        // Wrapped output = 12-byte IV || ciphertext || 16-byte (128-bit) GCM tag.
        assertTrue(
            "wrapped output must be at least IV (12) + tag (16) bytes",
            wrapped.size >= IV_SIZE + TAG_BITS / 8
        )

        val unwrapped = wrapper.unwrap(wrapped, ALIAS)
        assertArrayEquals(plaintext, unwrapped)
    }

    @Test
    fun `wrapped output begins with a 12-byte IV`() {
        val wrapper = AndroidKeystoreWrapper()
        val plaintext = ByteArray(32) { it.toByte() }

        val wrapped = wrapper.wrap(plaintext, ALIAS)
        val iv = wrapped.copyOfRange(0, IV_SIZE)

        assertEquals(IV_SIZE, iv.size)
        // The IV must not be all zeros (it is randomly generated).
        assertFalse("IV should not be all zeros", iv.all { it == 0.toByte() })

        // Reconstructing the ciphertext with the extracted IV must decrypt successfully, which
        // proves the first 12 bytes really are the IV used for encryption.
        val key = keyStore.getKey(ALIAS, null) as SecretKey
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.DECRYPT_MODE, key, GCMParameterSpec(TAG_BITS, iv))
        val ciphertextAndTag = wrapped.copyOfRange(IV_SIZE, wrapped.size)
        val decrypted = cipher.doFinal(ciphertextAndTag)
        assertArrayEquals(plaintext, decrypted)
    }

    @Test
    fun `tampered ciphertext fails to unwrap`() {
        val wrapper = AndroidKeystoreWrapper()
        val plaintext = "queued-money-moving-action".toByteArray()

        val wrapped = wrapper.wrap(plaintext, ALIAS)
        val tampered = wrapped.copyOf()
        // Flip a bit in the ciphertext body (after the IV, before the tag).
        val bodyIndex = IV_SIZE + 1
        tampered[bodyIndex] = (tampered[bodyIndex].toInt() xor 0x01).toByte()

        assertThrows(Exception::class.java) {
            wrapper.unwrap(tampered, ALIAS)
        }
    }

    @Test
    fun `tampered GCM tag fails to unwrap`() {
        val wrapper = AndroidKeystoreWrapper()
        val plaintext = "queued-money-moving-action".toByteArray()

        val wrapped = wrapper.wrap(plaintext, ALIAS)
        val tampered = wrapped.copyOf()
        // Flip a bit in the last byte, which is part of the 128-bit GCM authentication tag.
        val tagIndex = tampered.size - 1
        tampered[tagIndex] = (tampered[tagIndex].toInt() xor 0x01).toByte()

        assertThrows(Exception::class.java) {
            wrapper.unwrap(tampered, ALIAS)
        }
    }

    @Test
    fun `tampered IV fails to unwrap`() {
        val wrapper = AndroidKeystoreWrapper()
        val plaintext = "queued-money-moving-action".toByteArray()

        val wrapped = wrapper.wrap(plaintext, ALIAS)
        val tampered = wrapped.copyOf()
        tampered[0] = (tampered[0].toInt() xor 0x01).toByte()

        assertThrows(Exception::class.java) {
            wrapper.unwrap(tampered, ALIAS)
        }
    }

    @Test
    fun `truncated wrapped output fails to unwrap`() {
        val wrapper = AndroidKeystoreWrapper()
        val plaintext = "queued-money-moving-action".toByteArray()

        val wrapped = wrapper.wrap(plaintext, ALIAS)
        // Drop the last byte of the tag so the 128-bit tag is no longer intact.
        val truncated = wrapped.copyOfRange(0, wrapped.size - 1)

        assertThrows(Exception::class.java) {
            wrapper.unwrap(truncated, ALIAS)
        }
    }

    @Test
    fun `existing alias is reused and not regenerated`() {
        val wrapper = AndroidKeystoreWrapper()

        wrapper.wrap("first".toByteArray(), ALIAS)
        val keyAfterFirstWrap = keyStore.getKey(ALIAS, null) as SecretKey
        val generationCountAfterFirstWrap = keyStore.generationCount(ALIAS)

        wrapper.wrap("second".toByteArray(), ALIAS)
        val keyAfterSecondWrap = keyStore.getKey(ALIAS, null) as SecretKey
        val generationCountAfterSecondWrap = keyStore.generationCount(ALIAS)

        assertEquals(
            "wrap must not regenerate the key when the alias already exists",
            generationCountAfterFirstWrap,
            generationCountAfterSecondWrap
        )
        assertArrayEquals(
            "the same SecretKey instance must be reused",
            keyAfterFirstWrap.encoded,
            keyAfterSecondWrap.encoded
        )
    }

    @Test
    fun `data wrapped before a second wrap still unwraps with the reused key`() {
        val wrapper = AndroidKeystoreWrapper()
        val first = "first-payload".toByteArray()
        val second = "second-payload".toByteArray()

        val wrappedFirst = wrapper.wrap(first, ALIAS)
        wrapper.wrap(second, ALIAS)

        assertArrayEquals(first, wrapper.unwrap(wrappedFirst, ALIAS))
    }

    @Test
    fun `different aliases use different keys`() {
        val wrapper = AndroidKeystoreWrapper()
        val plaintext = "payload".toByteArray()

        val wrappedA = wrapper.wrap(plaintext, "alias-a")
        val wrappedB = wrapper.wrap(plaintext, "alias-b")

        val keyA = keyStore.getKey("alias-a", null) as SecretKey
        val keyB = keyStore.getKey("alias-b", null) as SecretKey
        assertFalse(
            "distinct aliases must not share a key",
            keyA.encoded.contentEquals(keyB.encoded)
        )

        assertArrayEquals(plaintext, wrapper.unwrap(wrappedA, "alias-a"))
        assertArrayEquals(plaintext, wrapper.unwrap(wrappedB, "alias-b"))
    }

    @Test
    fun `unwrap with a different alias fails`() {
        val wrapper = AndroidKeystoreWrapper()
        val wrapped = wrapper.wrap("payload".toByteArray(), "alias-a")

        assertThrows(Exception::class.java) {
            wrapper.unwrap(wrapped, "alias-b")
        }
    }

    @Test
    fun `empty plaintext round trips`() {
        val wrapper = AndroidKeystoreWrapper()
        val wrapped = wrapper.wrap(ByteArray(0), ALIAS)

        assertTrue(wrapped.size >= IV_SIZE + TAG_BITS / 8)
        assertArrayEquals(ByteArray(0), wrapper.unwrap(wrapped, ALIAS))
    }

    private companion object {
        const val ALIAS = "ethos_pending_actions_db_key"
        const val IV_SIZE = 12
        const val TAG_BITS = 128
    }
}

/**
 * Minimal in-memory KeyStore used by the fake provider. Only the operations the wrapper needs are
 * implemented: alias lookup, storing a generated key, and counting how many times a key was
 * generated for an alias.
 */
private class FakeAndroidKeyStore : KeyStore(
    FakeAndroidKeyStoreSpi(),
    null,
    "AndroidKeyStore"
) {
    private val spi = this.keyStoreSpi as FakeAndroidKeyStoreSpi

    fun getKey(alias: String, password: CharArray?): java.security.Key? = getKey(alias, password)

    fun generationCount(alias: String): Int = spi.generationCount(alias)
}

private class FakeAndroidKeyStoreSpi : KeyStoreSpi() {
    private val keys = mutableMapOf<String, SecretKey>()
    private val generations = mutableMapOf<String, Int>()

    override fun engineGetKey(alias: String, password: CharArray?): java.security.Key? = keys[alias]

    override fun engineGetCertificateChain(alias: String): Array<java.security.cert.Certificate>? = null

    override fun engineGetCertificate(alias: String): java.security.cert.Certificate? = null

    override fun engineGetCreationDate(alias: String): java.util.Date = java.util.Date(0L)

    override fun engineSetKeyEntry(
        alias: String,
        key: java.security.Key,
        password: CharArray?,
        chain: Array<java.security.cert.Certificate>?
    ) {
        keys[alias] = key as SecretKey
    }

    override fun engineSetKeyEntry(
        alias: String,
        key: ByteArray,
        chain: Array<java.security.cert.Certificate>?
    ) {
        throw UnsupportedOperationException("Not needed for tests")
    }

    override fun engineSetCertificateEntry(alias: String, cert: java.security.cert.Certificate?) {
        throw UnsupportedOperationException("Not needed for tests")
    }

    override fun engineDeleteEntry(alias: String) {
        keys.remove(alias)
    }

    override fun engineAliases(): java.util.Enumeration<String> =
        java.util.Collections.enumeration(keys.keys)

    override fun engineContainsAlias(alias: String): Boolean = keys.containsKey(alias)

    override fun engineSize(): Int = keys.size

    override fun engineIsKeyEntry(alias: String): Boolean = keys.containsKey(alias)

    override fun engineIsCertificateEntry(alias: String): Boolean = false

    override fun engineGetCertificateAlias(cert: java.security.cert.Certificate?): String? = null

    override fun engineStore(stream: java.io.OutputStream?, password: CharArray?) {
        // No-op: the fake store is purely in-memory.
    }

    override fun engineLoad(stream: java.io.InputStream?, password: CharArray?) {
        // No-op: the fake store is purely in-memory.
    }

    fun generationCount(alias: String): Int = generations[alias] ?: 0

    fun recordGeneration(alias: String) {
        generations[alias] = (generations[alias] ?: 0) + 1
    }
}

/**
 * Registers a JCE provider named "AndroidKeyStore" that serves [FakeAndroidKeyStore] and an AES
 * KeyGenerator which stores generated keys into that store when the alias is supplied via
 * [KeyGenerator.init] with a KeyGenParameterSpec-like parameter.
 */
private object FakeAndroidKeyStoreProvider {
    private const val PROVIDER_NAME = "AndroidKeyStore"

    fun install(store: FakeAndroidKeyStore) {
        Security.removeProvider(PROVIDER_NAME)
        val provider = FakeProvider(store)
        Security.insertProviderAt(provider, 1)
    }

    private class FakeProvider(private val store: FakeAndroidKeyStore) : Provider(PROVIDER_NAME, 1.0, "Fake AndroidKeyStore for tests") {
        init {
            put("KeyStore.AndroidKeyStore", FakeAndroidKeyStoreSpi::class.java.name)
            put("KeyGenerator.AES", FakeAesKeyGeneratorSpi::class.java.name)
        }
    }
}

/**
 * AES KeyGenerator that mirrors the AndroidKeyStore behaviour the wrapper relies on: when
 * initialised with a KeyGenParameterSpec, the generated key is persisted under the spec's alias
 * and an existing key for that alias is returned instead of generating a new one.
 */
private class FakeAesKeyGeneratorSpi : javax.crypto.KeyGeneratorSpi() {
    private var alias: String? = null
    private var keySize = 256
    private var random: SecureRandom? = null

    override fun engineInit(random: SecureRandom?) {
        this.random = random
    }

    override fun engineInit(params: java.security.spec.AlgorithmParameterSpec?, random: SecureRandom?) {
        this.random = random
        if (params != null) {
            // Reflectively read the alias from KeyGenParameterSpec without a compile-time
            // dependency on the Android SDK.
            val aliasMethod = params.javaClass.methods.firstOrNull { it.name == "getKeystoreAlias" }
            alias = aliasMethod?.invoke(params) as? String
            val sizeMethod = params.javaClass.methods.firstOrNull { it.name == "getKeySize" }
            (sizeMethod?.invoke(params) as? Int)?.let { if (it > 0) keySize = it }
        }
    }

    override fun engineInit(keysize: Int, random: SecureRandom?) {
        this.keySize = keysize
        this.random = random
    }

    override fun engineGenerateKey(): SecretKey {
        val store = currentStore()
        val currentAlias = alias
        if (store != null && currentAlias != null) {
            val existing = store.getKey(currentAlias, null) as? SecretKey
            if (existing != null) {
                return existing
            }
            val generated = generateAesKey(keySize)
            store.setKeyEntry(currentAlias, generated, null, null)
            recordGeneration(store, currentAlias)
            return generated
        }
        return generateAesKey(keySize)
    }

    private fun generateAesKey(bits: Int): SecretKey {
        val rng = random ?: SecureRandom()
        val raw = ByteArray(bits / 8)
        rng.nextBytes(raw)
        return javax.crypto.spec.SecretKeySpec(raw, "AES")
    }

    private fun currentStore(): FakeAndroidKeyStore? {
        val ks = KeyStore.getInstance("AndroidKeyStore")
        return ks as? FakeAndroidKeyStore
    }

    private fun recordGeneration(store: FakeAndroidKeyStore, alias: String) {
        val spi = store.javaClass.getDeclaredField("spi").apply { isAccessible = true }.get(store)
        val method = spi.javaClass.getDeclaredMethod("recordGeneration", String::class.java)
        method.isAccessible = true
        method.invoke(spi, alias)
    }
}