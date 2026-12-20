package cn.clbox.toolbox.core

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class RootShellTest {
    @Test fun validPackageNames() {
        assertTrue(RootShell.isSafePackageName("cn.clbox.toolbox"))
        assertTrue(RootShell.isSafePackageName("com.example.demo_1"))
    }
    @Test fun rejectInvalidNames() {
        listOf("", "foo", "-a.b", "foo..bar", "com.example;id", "com.x\nwhoami", "com.x && id", "com.x/../y").forEach {
            assertFalse(it, RootShell.isSafePackageName(it))
        }
    }
    @Test fun commandStatus() {
        assertTrue(CommandResult(0, "").success)
        assertFalse(CommandResult(-2, "").success)
        assertFalse(CommandResult(1, "").success)
    }
}
