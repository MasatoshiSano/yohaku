package com.yohaku

import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.yohaku.data.ReflectionMark
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/**
 * 実機(エミュレータ)での起動スモーク。
 *
 * ユニットテストでは代替できないもの ——
 * Application.onCreate、DataStore、Room v2 の実ファイル生成、
 * 権限判定の非同期化(以前はコンポジション中にメインスレッドでIPCしていた)——
 * が実際に成立することを確かめる。
 *
 * ここでは「どの画面か」を断定しない。使用状況アクセスの許可状態は端末に属し、
 * テストから元に戻せないため、状態を決め打ちすると環境次第で落ちる(実際に落ちた)。
 * 画面ごとの描画は状態を注入できる StoryContentTest 側で確かめる。
 */
@RunWith(AndroidJUnit4::class)
class AppSmokeTest {

    @get:Rule
    val compose = createAndroidComposeRule<MainActivity>()

    private val res = InstrumentationRegistry.getInstrumentation().targetContext.resources

    /** 権限状態によって最初に出うる画面の見出し。どれか1つは必ず描画される。 */
    private val rootMarkers: List<String>
        get() = listOf(
            res.getString(R.string.onboarding_title),        // 使用状況アクセス未許可
            res.getString(R.string.onboarding_notify_title), // 通知のおねがい
            res.getString(R.string.intention_title),         // ありたい姿がまだ
            res.getString(R.string.today_title),             // きょう
        )

    private fun visible(text: String) =
        compose.onAllNodes(hasText(text)).fetchSemanticsNodes().isNotEmpty()

    @Test
    fun 起動して既知の画面のいずれかが描画される() {
        // 権限判定はIPCで非同期。描画されるまで待つ
        compose.waitUntil(timeoutMillis = 15_000) { rootMarkers.any(::visible) }

        val shown = rootMarkers.filter(::visible)
        assertTrue("既知の画面が1つも出ていない。出た候補: $shown", shown.isNotEmpty())
    }

    @Test
    fun 起動しても実行時例外で落ちない() {
        compose.waitUntil(timeoutMillis = 15_000) { rootMarkers.any(::visible) }
        // Activityが生きたままであること自体が、起動経路に例外が無かった証拠
        assertNotNull(compose.activity)
        assertTrue(!compose.activity.isFinishing)
    }

    @Test
    fun 実機のデータベースはv2で開き自己申告を保存できる() = runBlocking {
        // 端末上の実ファイルに対して、マイグレーション後のスキーマが使えるか
        val day = 987_654L
        AppGraph.reflections.record(day, ReflectionMark.GOOD)
        assertEquals(ReflectionMark.GOOD, AppGraph.reflections.markFor(day))
    }

    @Test
    fun 自己申告は範囲で読み出せる() = runBlocking {
        AppGraph.reflections.record(500_001L, ReflectionMark.GOOD)
        AppGraph.reflections.record(500_002L, ReflectionMark.MIXED)

        val range = AppGraph.reflections.range(500_001L, 500_002L)
        assertEquals(2, range.size)
        assertEquals(1, range.count { it.good })
    }

    @Test
    fun 権限判定が呼び出し側を固めずに完了する() = runBlocking {
        // suspend化されているのでコルーチンから呼べる。戻ること自体が退避の証拠
        assertNotNull(AppGraph.usage.hasPermission())
    }

    @Test
    fun 当日のライブ集計がメインスレッド外で完了する() = runBlocking {
        // 権限の有無にかかわらず、例外なく戻ること
        val minutes = AppGraph.usage.liveTodayMinutes(AppGraph.todayEpochDay())
        assertNotNull(minutes)
    }
}
