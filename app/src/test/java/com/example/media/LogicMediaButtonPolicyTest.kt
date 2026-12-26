package com.example.media

import android.view.KeyEvent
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

    @Test fun rewindFastForwardStopAndUnknownCodesAreNotMisroutedAsTransport() {
        assertEquals(LogicMediaButtonAction.IGNORE, resolveLogicMediaButtonAction(86))
        assertEquals(LogicMediaButtonAction.IGNORE, resolveLogicMediaButtonAction(89))
        assertEquals(LogicMediaButtonAction.IGNORE, resolveLogicMediaButtonAction(90))
        assertEquals(LogicMediaButtonAction.IGNORE, resolveLogicMediaButtonAction(999))
    }
}
