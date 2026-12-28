package com.ultron.phone

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class WakeWordRulesTest {
    @Test fun ignoresOrdinarySpeech() {
        assertFalse(WakeWordRules.parse("open my documents").activated)
    }

    @Test fun recognizesWakeWordAlone() {
        val result = WakeWordRules.parse("Ultron")
        assertTrue(result.activated)
        assertEquals("", result.command)
    }

    @Test fun extractsCommandAfterWakeWord() {
        val result = WakeWordRules.parse("Ultron, open my Documents folder")
        assertTrue(result.activated)
        assertEquals("open my Documents folder", result.command)
    }

    @Test fun acceptsSpeechRecognitionVariant() {
        val result = WakeWordRules.parse("Ultra turn on the flashlight")
        assertTrue(result.activated)
        assertEquals("turn on the flashlight", result.command)
    }
}
