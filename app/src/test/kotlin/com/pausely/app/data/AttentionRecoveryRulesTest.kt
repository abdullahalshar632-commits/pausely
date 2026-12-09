package com.pausely.app.data

import org.junit.Assert.assertEquals
import org.junit.Test

class AttentionRecoveryRulesTest {

  @Test
  fun spanScore_rewardsHitsAndPenalizesFalseTaps() {
    assertEquals(100, AttentionRecoveryRules.spanScore(hits = 8, targets = 8, falseTaps = 0))
    assertEquals(70, AttentionRecoveryRules.spanScore(hits = 8, targets = 8, falseTaps = 3))
    assertEquals(0, AttentionRecoveryRules.spanScore(hits = 0, targets = 8, falseTaps = 2))
  }

  @Test
  fun spanScore_handlesNoTargetsWithoutCrashing() {
    assertEquals(0, AttentionRecoveryRules.spanScore(hits = 0, targets = 0, falseTaps = 0))
  }

  @Test
  fun distractionScore_countsOnlyCorrectDecisions() {
    assertEquals(100, AttentionRecoveryRules.distractionScore(correctDecisions = 20, totalTrials = 20))
    assertEquals(75, AttentionRecoveryRules.distractionScore(correctDecisions = 15, totalTrials = 20))
    assertEquals(0, AttentionRecoveryRules.distractionScore(correctDecisions = 0, totalTrials = 0))
  }

  @Test
  fun readingLevel_advancesOnlyAfterPassingCurrentLevel() {
    assertEquals(1, AttentionRecoveryRules.readingLevel(emptySet()))
    assertEquals(2, AttentionRecoveryRules.readingLevel(setOf(1)))
    assertEquals(3, AttentionRecoveryRules.readingLevel(setOf(1, 2)))
    // مستوى ٢ لوحده لا يفتح المستوى ١: التدرّج لازم يبدأ من الأول.
    assertEquals(1, AttentionRecoveryRules.readingLevel(setOf(2)))
  }

  @Test
  fun readingScore_isAccuracyPercent() {
    assertEquals(100, AttentionRecoveryRules.readingScore(correct = 2, total = 2))
    assertEquals(50, AttentionRecoveryRules.readingScore(correct = 1, total = 2))
    assertEquals(0, AttentionRecoveryRules.readingScore(correct = 0, total = 0))
  }

  @Test
  fun focusProgression_startsAtFiveAndCapsAtTwentyFive() {
    assertEquals(5, AttentionRecoveryRules.focusMinutes(completedFocusSessions = 0))
    assertEquals(10, AttentionRecoveryRules.focusMinutes(completedFocusSessions = 1))
    assertEquals(15, AttentionRecoveryRules.focusMinutes(completedFocusSessions = 2))
    assertEquals(20, AttentionRecoveryRules.focusMinutes(completedFocusSessions = 3))
    assertEquals(25, AttentionRecoveryRules.focusMinutes(completedFocusSessions = 4))
    assertEquals(25, AttentionRecoveryRules.focusMinutes(completedFocusSessions = 20))
    assertEquals(1, AttentionRecoveryRules.focusStage(completedFocusSessions = 0))
    assertEquals(5, AttentionRecoveryRules.focusStage(completedFocusSessions = 20))
  }

  @Test
  fun mindfulScore_isPauseCompletionPercent() {
    assertEquals(100, AttentionRecoveryRules.mindfulScore(pauses = 5, totalCards = 5))
    assertEquals(60, AttentionRecoveryRules.mindfulScore(pauses = 3, totalCards = 5))
    assertEquals(0, AttentionRecoveryRules.mindfulScore(pauses = 0, totalCards = 0))
  }
}
