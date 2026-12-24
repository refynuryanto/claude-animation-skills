package com.tebakbola.app

import androidx.lifecycle.SavedStateHandle
import com.tebakbola.app.domain.GameError
import com.tebakbola.app.ui.quiz.QuizPlayState
import com.tebakbola.app.ui.quiz.QuizPlayViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class QuizPlayViewModelTest {
    private val dispatcher = StandardTestDispatcher()
    private val game = FakeGame()

    @Before fun setUp() = Dispatchers.setMain(dispatcher)
    @After fun tearDown() = Dispatchers.resetMain()

    private fun TestScope.create(saved: SavedStateHandle = SavedStateHandle()) =
        QuizPlayViewModel("quiz", game, saved) { testScheduler.currentTime }.also { runCurrent() }

    private val QuizPlayViewModel.playing get() = state.value as QuizPlayState.Playing

    @Test fun `waktu habis mengirim jawaban kosong sekali`() = runTest(dispatcher) {
        val vm = create()
        advanceTimeBy(14_900)
        runCurrent()
        assertTrue(game.answers.isEmpty())
        assertEquals(100L, vm.playing.remainingMs)
        advanceTimeBy(200)
        runCurrent()
        assertEquals(listOf<String?>(null), game.answers)
        advanceTimeBy(1_200)
        runCurrent()
        assertEquals(1, vm.playing.session.index)
    }

    @Test fun `ketukan ganda hanya menghitung jawaban pertama`() = runTest(dispatcher) {
        val vm = create()
        vm.answer("A")
        vm.answer("B")
        runCurrent()
        assertEquals(listOf<String?>("A"), game.answers)
        assertTrue(vm.playing.outcome!!.correct)
    }

    @Test fun `interstitial tampil sekali sebelum hasil`() = runTest(dispatcher) {
        val vm = create()
        repeat(2) {
            vm.answer("A")
            advanceTimeBy(1_300)
            runCurrent()
        }
        assertFalse((vm.state.value as QuizPlayState.Finished).revealed)
        val ads = FakeAds()
        vm.revealResult(ads)
        vm.revealResult(ads)
        runCurrent()
        assertTrue((vm.state.value as QuizPlayState.Finished).revealed)
        assertEquals(1, ads.interstitials)
    }

    @Test fun `50-50 menunggu konfirmasi iklan yang telat`() = runTest(dispatcher) {
        game.pendingRewards = 2
        val vm = create()
        vm.useLifeline(FakeAds())
        advanceTimeBy(3_100)
        runCurrent()
        assertEquals(listOf("B", "C"), vm.playing.session.question!!.eliminated)
        assertFalse(vm.playing.locked)
        assertTrue(game.answers.isEmpty())
    }

    @Test fun `50-50 tanpa konfirmasi melanjutkan soal`() = runTest(dispatcher) {
        game.pendingRewards = 99
        val vm = create()
        vm.useLifeline(FakeAds())
        advanceTimeBy(10_600)
        runCurrent()
        assertEquals("end:false", game.calls.last())
        assertFalse(vm.playing.locked)
    }

    @Test fun `iklan belum siap tidak menghabiskan bantuan`() = runTest(dispatcher) {
        val vm = create()
        vm.useLifeline(FakeAds(rewardedReady = false))
        runCurrent()
        assertFalse("begin" in game.calls)
        assertFalse(vm.playing.locked)
        vm.answer("A")
        runCurrent()
    }

    @Test fun `gagal jaringan bisa dimuat ulang tanpa sesi baru`() = runTest(dispatcher) {
        val vm = create()
        game.failNext = GameError.NETWORK
        vm.answer("A")
        runCurrent()
        assertEquals(QuizPlayState.Failed(GameError.NETWORK), vm.state.value)
        vm.load()
        runCurrent()
        assertEquals(0, vm.playing.session.index)
        assertEquals(1, game.calls.count { it == "start" })
        vm.answer("A")
        runCurrent()
    }
}
