package com.example.media

import android.view.KeyEvent
import com.example.model.BtCallPhase
import com.example.model.MediaSourceType
import org.junit.Assert.assertEquals
import org.junit.Test

class LogicMediaButtonPolicyTest {
    @Test fun nextAndPreviousCodesKeepTheirVerifiedMeanings() {
        assertEquals(LogicMediaButtonAction.NEXT, resolveLogicMediaButtonAction(KeyEvent.KEYCODE_MEDIA_NEXT))
        assertEquals(LogicMediaButtonAction.NEXT, resolveLogicMediaButtonAction(87))
        assertEquals(LogicMediaButtonAction.PREVIOUS, resolveLogicMediaButtonAction(KeyEvent.KEYCODE_MEDIA_PREVIOUS))
        assertEquals(LogicMediaButtonAction.PREVIOUS, resolveLogicMediaButtonAction(88))
    }

    @Test fun toggleAndExplicitPlayPauseCodesRemainDistinct() {
        assertEquals(LogicMediaButtonAction.PLAY_PAUSE, resolveLogicMediaButtonAction(KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE))
        assertEquals(LogicMediaButtonAction.PLAY_PAUSE, resolveLogicMediaButtonAction(KeyEvent.KEYCODE_HEADSETHOOK))
        assertEquals(LogicMediaButtonAction.PLAY, resolveLogicMediaButtonAction(126))
        assertEquals(LogicMediaButtonAction.PAUSE, resolveLogicMediaButtonAction(127))
    }

    @Test fun rewindAndFastForwardAreRadioOnlyStationNavigationAliases() {
        assertEquals(
            LogicMediaButtonAction.PREVIOUS,
            resolveLogicMediaButtonAction(KeyEvent.KEYCODE_MEDIA_REWIND, radioSourceActive = true)
        )
        assertEquals(
            LogicMediaButtonAction.NEXT,
            resolveLogicMediaButtonAction(KeyEvent.KEYCODE_MEDIA_FAST_FORWARD, radioSourceActive = true)
        )
        assertEquals(LogicMediaButtonAction.IGNORE, resolveLogicMediaButtonAction(89))
        assertEquals(LogicMediaButtonAction.IGNORE, resolveLogicMediaButtonAction(90))
        assertEquals(LogicMediaButtonAction.IGNORE, resolveLogicMediaButtonAction(89, radioSourceActive = false))
        assertEquals(LogicMediaButtonAction.IGNORE, resolveLogicMediaButtonAction(90, radioSourceActive = false))
        assertEquals(LogicMediaButtonAction.IGNORE, resolveLogicMediaButtonAction(86))
        assertEquals(LogicMediaButtonAction.IGNORE, resolveLogicMediaButtonAction(999))
    }

    @Test fun authoritativeLogicSourceWinsOverAStaleCombinedMediaSource() {
        assertEquals(
            MediaSourceType.USB_MUSIC,
            resolveLogicMediaButtonSource(1, 4096, BtCallPhase.IDLE, MediaSourceType.RADIO)
        )
        assertEquals(
            MediaSourceType.BLUETOOTH_MUSIC,
            resolveLogicMediaButtonSource(4099, 4096, BtCallPhase.IDLE, MediaSourceType.RADIO)
        )
    }

    @Test fun activeCallsBlockPlaybackAndUnknownLogicFallsBackSafely() {
        assertEquals(
            MediaSourceType.BT_CALL,
            resolveLogicMediaButtonSource(1, 13, BtCallPhase.IDLE, MediaSourceType.USB_MUSIC)
        )
        assertEquals(
            MediaSourceType.BT_CALL,
            resolveLogicMediaButtonSource(3, 4096, BtCallPhase.OUTGOING_OR_ACTIVE, MediaSourceType.RADIO)
        )
        assertEquals(
            MediaSourceType.RADIO,
            resolveLogicMediaButtonSource(4096, 4096, BtCallPhase.IDLE, MediaSourceType.RADIO)
        )
    }
}
