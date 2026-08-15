package com.yohaku.ui.story

import android.content.res.Configuration
import android.content.res.Resources
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import java.util.Locale
import com.yohaku.R
import com.yohaku.domain.Comparison
import com.yohaku.domain.Story
import com.yohaku.domain.Trend
import com.yohaku.ui.theme.YohakuTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/**
 * 物語画面の描画。状態ごとに何が出るかを実機(エミュレータ)で確認する。
 */
private const val INTENTION = "夜は、あなたの隣で過ごしたい"

@RunWith(AndroidJUnit4::class)
class StoryContentTest {

    @get:Rule
    val compose = createComposeRule()

    private val context = InstrumentationRegistry.getInstrumentation().targetContext
    private val res = context.resources

    /** 端末ロケールに関係なく、指定ロケールの文言を取る。 */
    private fun resourcesFor(locale: Locale): Resources =
        context.createConfigurationContext(
            Configuration(context.resources.configuration).apply { setLocale(locale) },
        ).resources

    /** 画面に実際に出る願いの行(ロケールで括弧が変わるのでリソースから組む)。 */
    private val quotedIntention: String
        get() = res.getString(R.string.story_intention_quote, INTENTION)

    private fun show(state: StoryUiState, onOpenPaywall: () -> Unit = {}) {
        compose.setContent {
            YohakuTheme(darkTheme = false, dynamicColor = false) {
                StoryContent(state = state, onBack = {}, onOpenPaywall = onOpenPaywall)
            }
        }
    }

    @Test
    fun proでなければ案内と導線が出て物語は出ない() {
        show(StoryUiState(loading = false, isPro = false, story = readyStory()))

        compose.onNodeWithText(res.getString(R.string.story_locked_title)).assertIsDisplayed()
        compose.onNodeWithText(res.getString(R.string.story_locked_cta)).assertIsDisplayed()
        // Pro前は中身を出さない
        compose.onNodeWithText(quotedIntention).assertDoesNotExist()
    }

    @Test
    fun 導線を押すとペイウォールへ抜ける() {
        var opened = 0
        show(StoryUiState(loading = false, isPro = false, story = readyStory())) { opened++ }

        compose.onNodeWithText(res.getString(R.string.story_locked_cta)).performClick()

        assertEquals(1, opened)
    }

    @Test
    fun proなら願いと丸三角と平均が出る() {
        show(StoryUiState(loading = false, isPro = true, story = readyStory()))

        compose.onNodeWithText(quotedIntention).assertIsDisplayed()
        compose.onNodeWithText(res.getString(R.string.story_weeks, 9)).assertIsDisplayed()
        compose.onNodeWithText(res.getString(R.string.story_marks, 12, 9)).assertIsDisplayed()
        // 減った分が言葉で出る
        compose.onNodeWithText(
            res.getString(R.string.story_change_less, res.getString(R.string.dur_m, 32)),
        ).assertIsDisplayed()
    }

    @Test
    fun 比較できる前の記録が無ければその旨を出す() {
        show(
            StoryUiState(
                loading = false,
                isPro = true,
                story = readyStory().copy(previousAverageMinutes = null, change = null),
            ),
        )
        compose.onNodeWithText(res.getString(R.string.story_change_none)).assertIsDisplayed()
    }

    @Test
    fun 願いが未設定なら物語ではなく問いを出す() {
        show(StoryUiState(loading = false, isPro = true, story = Story.NoIntention))

        compose.onNodeWithText(res.getString(R.string.story_no_intention)).assertIsDisplayed()
        compose.onNodeWithText(res.getString(R.string.story_locked_cta)).assertDoesNotExist()
    }

    @Test
    fun 四週間に満たなければ残り日数を出す() {
        show(StoryUiState(loading = false, isPro = true, story = Story.Gathering(18)))
        compose.onNodeWithText(res.getString(R.string.story_gathering, 18)).assertIsDisplayed()
    }

    @Test
    fun 日数は足りても記録が足りなければそう伝える() {
        show(StoryUiState(loading = false, isPro = true, story = Story.Gathering(0)))
        compose.onNodeWithText(res.getString(R.string.story_gathering_no_data)).assertIsDisplayed()
    }

    @Test
    fun 読み込み中は何も断定しない() {
        show(StoryUiState(loading = true))

        compose.onNodeWithText(res.getString(R.string.story_locked_title)).assertDoesNotExist()
        compose.onNodeWithText(res.getString(R.string.story_no_intention)).assertDoesNotExist()
        // 画面自体は出ている
        compose.onNodeWithText(res.getString(R.string.story_title)).assertIsDisplayed()
    }

    @Test
    fun ペイウォール前の文言が画面に出ている() {
        show(StoryUiState(loading = false, isPro = false, story = readyStory()))
        compose.onNodeWithText(res.getString(R.string.story_locked_body)).assertIsDisplayed()
    }

    @Test
    fun 記録が無料であることを日英どちらの文言でも約束している() {
        // ADR-0001 の核心。端末ロケールに依存せず、両方の文言を直接確かめる
        val ja = resourcesFor(Locale.JAPANESE).getString(R.string.story_locked_body)
        val en = resourcesFor(Locale.ENGLISH).getString(R.string.story_locked_body)

        assertTrue("日本語の文言に「無料」が無い: $ja", ja.contains("無料"))
        assertTrue("英語の文言に free が無い: $en", en.contains("free"))
    }

    private fun readyStory() = Story.Ready(
        intentionText = INTENTION,
        weeks = 9,
        goodDays = 12,
        mixedDays = 9,
        recentAverageMinutes = 128,
        previousAverageMinutes = 160,
        change = Comparison(32, Trend.LESS),
    )
}
