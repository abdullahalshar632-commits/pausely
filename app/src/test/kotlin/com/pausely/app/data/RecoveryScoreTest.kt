package com.pausely.app.data

import com.pausely.app.R
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** يغطي بنود التقييم الخمسة، السقوف، خط الأساس البديل، وحدود الحكم. */
class RecoveryScoreTest {

  private val watched = listOf(WatchedApp("com.instagram.android", 30))

  // ترتيب البنود ثابت في RecoveryScore.calculate — بنستخدمه بدل السقف،
  // لأن سقفين بيتشاركوا نفس الرقم (٢٥ للحدود والتركيز، و٢٠ للشاشة والمواقع).
  private val limitsIndex = 0
  private val screenIndex = 1
  private val focusIndex = 2
  private val sitesIndex = 3
  private val activitiesIndex = 4

  private fun input(
    usageMillis: Map<String, Long> = mapOf("com.instagram.android" to 10 * 60_000L),
    screenTimeMillis: Long = 0L,
    baselineDailyMillis: Long = 0L,
    focusMinutes: Int = 0,
    blockSitesEnabled: Boolean = false,
    blockedAttempts: Int = 0,
    completedActivities: Int = 0,
  ) = RecoveryScore.Input(
    watched = watched,
    usageMillis = usageMillis,
    screenTimeMillis = screenTimeMillis,
    baselineDailyMillis = baselineDailyMillis,
    focusMinutes = focusMinutes,
    blockSitesEnabled = blockSitesEnabled,
    blockedAttempts = blockedAttempts,
    completedActivities = completedActivities,
  )

  private fun points(score: RecoveryScore.Score, index: Int): Int = score.parts[index].points

  @Test
  fun `parts keep their documented order and maxima`() {
    val score = RecoveryScore.calculate(input())

    assertEquals(
      listOf(25, 20, 25, 20, 10),
      score.parts.map { it.max },
    )
    assertEquals(
      listOf(
        R.string.score_limits,
        R.string.score_screen,
        R.string.score_focus,
        R.string.score_sites,
        R.string.score_activities,
      ),
      score.parts.map { it.labelRes },
    )
  }

  @Test
  fun `a clean day with every bucket full scores one hundred`() {
    val score =
      RecoveryScore.calculate(
        input(focusMinutes = 25, blockSitesEnabled = true, completedActivities = 1)
      )

    assertEquals(100, score.total)
    assertEquals(100, score.max)
    assertEquals(25, points(score, limitsIndex))
    assertEquals(20, points(score, screenIndex))
    assertEquals(25, points(score, focusIndex))
    assertEquals(20, points(score, sitesIndex))
    assertEquals(10, points(score, activitiesIndex))
  }

  @Test
  fun `no watched apps scores nothing for the limits bucket`() {
    val score =
      RecoveryScore.calculate(
        RecoveryScore.Input(
          watched = emptyList(),
          usageMillis = emptyMap(),
          screenTimeMillis = 0L,
          baselineDailyMillis = 60 * 60_000L,
          focusMinutes = 0,
          blockSitesEnabled = false,
          blockedAttempts = 0,
          completedActivities = 0,
        )
      )

    assertEquals(0, points(score, limitsIndex))
  }

  @Test
  fun `limits bucket splits evenly per app and decays over the limit`() {
    val onLimit =
      RecoveryScore.calculate(input(usageMillis = mapOf("com.instagram.android" to 30 * 60_000L)))
    assertEquals(25, points(onLimit, limitsIndex))

    val double =
      RecoveryScore.calculate(input(usageMillis = mapOf("com.instagram.android" to 60 * 60_000L)))
    assertEquals(13, points(double, limitsIndex))

    val half =
      RecoveryScore.calculate(input(usageMillis = mapOf("com.instagram.android" to 15 * 60_000L)))
    assertEquals(25, points(half, limitsIndex))
  }

  @Test
  fun `limits bucket averages across apps`() {
    val twoApps = listOf(WatchedApp("a", 30), WatchedApp("b", 30))
    val score =
      RecoveryScore.calculate(
        RecoveryScore.Input(
          watched = twoApps,
          usageMillis = mapOf("a" to 30 * 60_000L, "b" to 60 * 60_000L),
          screenTimeMillis = 0L,
          baselineDailyMillis = 60 * 60_000L,
          focusMinutes = 0,
          blockSitesEnabled = false,
          blockedAttempts = 0,
          completedActivities = 0,
        )
      )

    // (١ + ٠.٥) / ٢ = ٠.٧٥ → ١٨.٧٥ → ١٩
    assertEquals(19, points(score, limitsIndex))
  }

  @Test
  fun `focus bucket caps at the daily target`() {
    fun focusPoints(minutes: Int) =
      points(RecoveryScore.calculate(input(focusMinutes = minutes)), focusIndex)

    assertEquals(0, focusPoints(0))
    assertEquals(12, focusPoints(12))
    assertEquals(25, focusPoints(25))
    assertEquals(25, focusPoints(90))
  }

  @Test
  fun `sites bucket needs the toggle and loses ten per blocked attempt`() {
    fun sitesPoints(enabled: Boolean, attempts: Int) =
      points(
        RecoveryScore.calculate(input(blockSitesEnabled = enabled, blockedAttempts = attempts)),
        sitesIndex,
      )

    assertEquals(0, sitesPoints(false, 0))
    assertEquals(20, sitesPoints(true, 0))
    assertEquals(10, sitesPoints(true, 1))
    assertEquals(0, sitesPoints(true, 2))
    assertEquals(0, sitesPoints(true, 9))
  }

  @Test
  fun `one confirmed activity is enough for the activities bucket`() {
    assertEquals(0, points(RecoveryScore.calculate(input(completedActivities = 0)), activitiesIndex))
    assertEquals(10, points(RecoveryScore.calculate(input(completedActivities = 3)), activitiesIndex))
  }

  @Test
  fun `screen bucket uses a three hour baseline when no history exists`() {
    fun screenPoints(screenMillis: Long) =
      points(
        RecoveryScore.calculate(input(screenTimeMillis = screenMillis, baselineDailyMillis = 0L)),
        screenIndex,
      )

    // المرجع البديل ٣ ساعات، والسقف ١.٥ × المرجع = ٤.٥ ساعة.
    assertEquals(20, screenPoints(0L))
    assertEquals(7, screenPoints(3 * 60 * 60_000L))
    assertEquals(0, screenPoints(3 * 90L * 60_000L))
  }

  @Test
  fun `screen bucket compares against the stored baseline when available`() {
    val score =
      RecoveryScore.calculate(
        input(screenTimeMillis = 90 * 60_000L, baselineDailyMillis = 90 * 60_000L)
      )
    // ١ − ٩٠/١٣٥ = ٠.٣٣٣ → ٧ من ٢٠
    assertEquals(7, points(score, screenIndex))
  }

  @Test
  fun `verdict thresholds are inclusive on the lower bound`() {
    assertEquals(R.string.score_verdict_great, RecoveryScore.verdictRes(85))
    assertEquals(R.string.score_verdict_good, RecoveryScore.verdictRes(84))
    assertEquals(R.string.score_verdict_good, RecoveryScore.verdictRes(60))
    assertEquals(R.string.score_verdict_ok, RecoveryScore.verdictRes(59))
    assertEquals(R.string.score_verdict_ok, RecoveryScore.verdictRes(35))
    assertEquals(R.string.score_verdict_low, RecoveryScore.verdictRes(34))
  }

  @Test
  fun `score never exceeds its maximum for extreme input`() {
    val score =
      RecoveryScore.calculate(
        input(
          usageMillis = mapOf("com.instagram.android" to Long.MAX_VALUE / 2),
          focusMinutes = 1_000,
          blockSitesEnabled = true,
          completedActivities = 1_000,
        )
      )

    assertTrue(score.total <= score.max)
    assertTrue(score.total >= 0)
  }
}
