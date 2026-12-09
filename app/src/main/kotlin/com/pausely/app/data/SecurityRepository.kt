package com.pausely.app.data

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import java.security.MessageDigest
import java.security.SecureRandom
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

private val Context.securityStore: DataStore<Preferences> get() = preferencesStore(this, "security")

/**
 * قفل الإعدادات الحساسة (رقم سري + بصمة).
 *
 * لا يُخزَّن الرقم السري نفسه: نخزّن ملحًا عشوائيًا وبصمة SHA-256(ملح + رقم).
 * القفل محلي بالكامل، ولا يوجد أي مسار لاستعادة الرقم السري (هذا مقصود).
 */
class SecurityRepository(context: Context) {

  private val dataStore = context.applicationContext.securityStore
  private val saltKey = stringPreferencesKey("pin_salt")
  private val hashKey = stringPreferencesKey("pin_hash")

  init {
    ensureObserver()
  }

  /**
   * حالة مشتركة بين كل الشاشات. القيمة الابتدائية null معناها «لسه بنقرأ»،
   * مش «مفيش رقم». بعد إنشاء رقم بنحدّثها فورًا، فلا تضغط ضغطة سريعة تانية
   * وتشوف false قديمة وتفتح شاشة «إنشاء رقم» من جديد.
   */
  val pinIsSet: StateFlow<Boolean?> = pinState

  /** قراءة مباشرة من التخزين لمن يريد قرارًا آمنًا خارج دورة الواجهة. */
  suspend fun isPinSet(): Boolean = dataStore.data.first()[hashKey] != null

  /**
   * ينشئ رقمًا سريًا فقط لو مفيش رقم موجود. الفحص والكتابة داخل `edit` واحدة،
   * فأي طلبين متزامنين لا يمكن أن يكتب واحد فوق رقم الجهاز الموجود.
   *
   * @return true لو اتعمل رقم جديد، false لو كان فيه رقم بالفعل.
   */
  suspend fun setPinIfUnset(pin: String): Boolean {
    val salt = ByteArray(16).also { SecureRandom().nextBytes(it) }.toHex()
    val hash = hashOf(salt, pin)
    var created = false
    dataStore.edit { preferences ->
      if (preferences[hashKey] == null) {
        preferences[saltKey] = salt
        preferences[hashKey] = hash
        created = true
      }
    }
    // موجود أو اتعمل دلوقتي: الحالة المؤكدة هي «فيه رقم» فورًا، بدون انتظار
    // إعادة قراءة DataStore. ده يمنع أي ضغطة سريعة تانية من عرض وضع الإنشاء.
    pinState.value = true
    return created
  }

  /** يغيّر الرقم السري (أو ينشئه) ويكتبه فوق القديم. التحقق من القديم مسؤولية الواجهة. */
  suspend fun changePin(newPin: String) {
    val salt = ByteArray(16).also { SecureRandom().nextBytes(it) }.toHex()
    val hash = hashOf(salt, newPin)
    dataStore.edit { preferences ->
      preferences[saltKey] = salt
      preferences[hashKey] = hash
    }
    pinState.value = true
  }

  suspend fun clearPin() {
    dataStore.edit { preferences ->
      preferences.remove(saltKey)
      preferences.remove(hashKey)
    }
    pinState.value = false
  }

  private fun ensureObserver() {
    synchronized(observerLock) {
      if (observerStarted) return
      observerStarted = true
      observerScope.launch {
        dataStore.data.collect { preferences ->
          val hasPin = preferences[hashKey] != null
          // لا نخلي قراءة قديمة (false) تلغي تأكيدًا محليًا أحدث (true).
          if (hasPin || pinState.value != true) pinState.value = hasPin
        }
      }
    }
  }

  /** التحقق من الرقم السري. */
  suspend fun verify(pin: String): Boolean {
    val preferences = dataStore.data.first()
    val salt = preferences[saltKey] ?: return false
    val expected = preferences[hashKey] ?: return false
    return hashOf(salt, pin) == expected
  }

  private fun hashOf(salt: String, pin: String): String =
    MessageDigest.getInstance("SHA-256")
      .digest("$salt:$pin".toByteArray())
      .joinToString(separator = "") { "%02x".format(it) }

  private fun ByteArray.toHex(): String = joinToString(separator = "") { "%02x".format(it) }

  companion object {
    /** أقل طول مقبول للرقم السري. */
    const val MIN_PIN_LENGTH = 4

    private val pinState = MutableStateFlow<Boolean?>(null)
    private val observerScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val observerLock = Any()
    private var observerStarted = false
  }
}
