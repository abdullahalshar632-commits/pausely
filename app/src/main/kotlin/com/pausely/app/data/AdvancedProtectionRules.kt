package com.pausely.app.data

/** الصلاحيات والحمايات اللي ممكن المستخدم أو النظام يعطّلها من برّه التطبيق. */
enum class TamperKind(val id: String) {
  UsageAccess("usage"),
  Overlay("overlay"),
  Notifications("notifications"),
  BrowserService("browser_service"),
  BatteryExemption("battery"),
  DeviceAdmin("device_admin"),
  NotificationListener("notification_listener"),
  DndAccess("dnd_access"),
  VpnConsent("vpn_consent");

  companion object {
    fun fromId(id: String?): TamperKind? = entries.firstOrNull { it.id == id }
  }
}

data class TamperEvent(val kind: TamperKind, val atMillis: Long)

data class ProtectionHealth(
  val usageAccess: Boolean = false,
  val overlay: Boolean = false,
  val notifications: Boolean = false,
  val browserService: Boolean = false,
  val batteryExemption: Boolean = false,
  val deviceAdmin: Boolean = false,
  val notificationListener: Boolean = false,
  val dndAccess: Boolean = false,
  val vpnConsent: Boolean = false,
) {
  fun isOn(kind: TamperKind): Boolean =
    when (kind) {
      TamperKind.UsageAccess -> usageAccess
      TamperKind.Overlay -> overlay
      TamperKind.Notifications -> notifications
      TamperKind.BrowserService -> browserService
      TamperKind.BatteryExemption -> batteryExemption
      TamperKind.DeviceAdmin -> deviceAdmin
      TamperKind.NotificationListener -> notificationListener
      TamperKind.DndAccess -> dndAccess
      TamperKind.VpnConsent -> vpnConsent
    }

  val enabledCount: Int
    get() = TamperKind.entries.count(::isOn)

  companion object {
    val CRITICAL = listOf(TamperKind.UsageAccess, TamperKind.Overlay, TamperKind.BrowserService)
  }
}

object AdvancedProtectionRules {

  const val EMERGENCY_MINUTES = 10

  fun emergencyActive(untilMillis: Long, nowMillis: Long = System.currentTimeMillis()): Boolean =
    untilMillis > nowMillis

  /**
   * التغييرات من «مفعّل» إلى «معطّل» فقط. أول قراءة (previous = null) بتبني خط
   * الأساس، فما بنعتبرش صلاحية كانت ناقصة أصلًا محاولة تعطيل.
   */
  fun lostPermissions(
    previous: ProtectionHealth?,
    current: ProtectionHealth,
  ): List<TamperKind> {
    if (previous == null) return emptyList()
    return TamperKind.entries.filter { kind -> previous.isOn(kind) && !current.isOn(kind) }
  }

  fun encodeHealth(health: ProtectionHealth): String =
    TamperKind.entries.joinToString(",") { kind -> "${kind.id}=${if (health.isOn(kind)) 1 else 0}" }

  fun decodeHealth(raw: String?): ProtectionHealth? {
    if (raw.isNullOrBlank()) return null
    val values =
      raw.split(',').mapNotNull { part ->
        val separator = part.indexOf('=')
        if (separator <= 0) null
        else part.substring(0, separator) to (part.substring(separator + 1) == "1")
      }.toMap()
    if (values.isEmpty()) return null
    fun value(kind: TamperKind): Boolean = values[kind.id] ?: false
    return ProtectionHealth(
      usageAccess = value(TamperKind.UsageAccess),
      overlay = value(TamperKind.Overlay),
      notifications = value(TamperKind.Notifications),
      browserService = value(TamperKind.BrowserService),
      batteryExemption = value(TamperKind.BatteryExemption),
      deviceAdmin = value(TamperKind.DeviceAdmin),
      notificationListener = value(TamperKind.NotificationListener),
      dndAccess = value(TamperKind.DndAccess),
      vpnConsent = value(TamperKind.VpnConsent),
    )
  }

  fun encodeEvents(events: List<TamperEvent>): String =
    events.joinToString("\n") { event -> "${event.atMillis}|${event.kind.id}" }

  fun decodeEvents(raw: String?): List<TamperEvent> =
    raw.orEmpty()
      .lineSequence()
      .mapNotNull { line ->
        val separator = line.indexOf('|')
        if (separator <= 0) return@mapNotNull null
        val at = line.substring(0, separator).toLongOrNull() ?: return@mapNotNull null
        val kind = TamperKind.fromId(line.substring(separator + 1)) ?: return@mapNotNull null
        TamperEvent(kind, at)
      }
      .sortedByDescending { it.atMillis }
      .take(30)
      .toList()
}
