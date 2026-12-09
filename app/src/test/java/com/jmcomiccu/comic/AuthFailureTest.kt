package com.jmcomiccu.comic

import io.kazusa.jmcomic.core.result.JmxError
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class AuthFailureTest {
    @Test
    fun expiredSessionsAreAuthFailures() {
        assertTrue(JmxError.Http(401, "unauthorized").isAuthFailure())
        assertTrue(JmxError.Api(401, "x").isAuthFailure())
        assertTrue(JmxError.Api(500, "請先登入會員").isAuthFailure())
    }

    @Test
    fun otherErrorsAreNotAuthFailures() {
        assertFalse(JmxError.Http(500, "server").isAuthFailure())
        assertFalse(JmxError.Api(400, "bad request").isAuthFailure())
        assertFalse(JmxError.Network("offline").isAuthFailure())
    }
}
