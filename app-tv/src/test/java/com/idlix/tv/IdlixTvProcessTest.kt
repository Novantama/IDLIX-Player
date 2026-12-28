package com.idlix.tv

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class IdlixTvProcessTest {

    @Test
    fun isMainProcessName_returnsTrueForMainProcess() {
        assertTrue(isMainProcessName("com.idlix.tv", "com.idlix.tv"))
    }

    @Test
    fun isMainProcessName_returnsFalseForVerifyProcess() {
        assertFalse(isMainProcessName("com.idlix.tv:verify", "com.idlix.tv"))
    }

    @Test
    fun isMainProcessName_returnsFalseForDebugVerifyProcess() {
        assertFalse(isMainProcessName("com.idlix.tv.debug:verify", "com.idlix.tv.debug"))
    }

    @Test
    fun isMainProcessName_returnsTrueForNullProcessName() {
        assertTrue(isMainProcessName(null, "com.idlix.tv"))
    }

    @Test
    fun isMainProcessName_returnsTrueForEmptyProcessName() {
        assertTrue(isMainProcessName("", "com.idlix.tv"))
    }
}
