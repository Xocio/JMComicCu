package com.zeroui.baselineprofile

import androidx.benchmark.macro.MacrobenchmarkScope
import androidx.test.uiautomator.By
import androidx.test.uiautomator.Direction
import androidx.test.uiautomator.Until

/** Package of the app under test. */
const val TargetPackage = "com.jmcomiccu"

private const val WaitMillis = 5_000L
private const val FeedScreens = 4
private const val FeedPauseMillis = 600L
private const val DetailWaitMillis = 2_500L
private const val SwipeSteps = 30

/** Reads a string of the target app by resource name. */
private fun MacrobenchmarkScope.targetString(name: String): String {
    val resources = instrumentation.context.packageManager.getResourcesForApplication(TargetPackage)
    return resources.getString(resources.getIdentifier(name, "string", TargetPackage))
}

/** Types the agreement phrase, accepts the user agreement and finishes the appearance setup when they are showing. */
fun MacrobenchmarkScope.passWelcome() {
    val settings = targetString("app_settings")
    device.executeShellCommand("pm grant $TargetPackage android.permission.POST_NOTIFICATIONS")
    if (device.wait(Until.hasObject(By.desc(settings)), WaitMillis)) return
    val field = device.findObject(By.clazz("android.widget.EditText")) ?: return
    field.text = targetString("agreement_phrase")
    device.waitForIdle()
    device.findObject(By.text(targetString("agreement_accept")))?.click()
    val done = targetString("setup_done")
    if (device.wait(Until.hasObject(By.text(done)), WaitMillis) != true) {
        device.findObject(By.scrollable(true))?.scrollUntil(Direction.DOWN, Until.findObject(By.text(done)))
    }
    device.findObject(By.text(done))?.click()
    device.wait(Until.hasObject(By.desc(settings)), WaitMillis)
}

/** Scrolls the home feed down a few screens and back up. */
fun MacrobenchmarkScope.scrollFeed() {
    val x = device.displayWidth / 2
    val top = device.displayHeight / 4
    val bottom = device.displayHeight * 3 / 4
    repeat(FeedScreens) {
        device.swipe(x, bottom, x, top, SwipeSteps)
        device.waitForIdle()
        Thread.sleep(FeedPauseMillis)
    }
    repeat(FeedScreens) {
        device.swipe(x, top, x, bottom, SwipeSteps)
        device.waitForIdle()
    }
}

/** Opens the first feed card, scrolls its detail page and returns. */
fun MacrobenchmarkScope.openDetail() {
    device.click(device.displayWidth / 4, device.displayHeight / 3)
    device.waitForIdle()
    Thread.sleep(DetailWaitMillis)
    val x = device.displayWidth / 2
    repeat(2) {
        device.swipe(x, device.displayHeight * 3 / 4, x, device.displayHeight / 4, SwipeSteps)
        device.waitForIdle()
    }
    device.pressBack()
    device.waitForIdle()
}

/** Swipes across the main tabs and back. */
fun MacrobenchmarkScope.swipeTabs() {
    val width = device.displayWidth
    val y = device.displayHeight / 2
    repeat(2) {
        device.swipe(width * 4 / 5, y, width / 5, y, SwipeSteps)
        device.waitForIdle()
    }
    repeat(2) {
        device.swipe(width / 5, y, width * 4 / 5, y, SwipeSteps)
        device.waitForIdle()
    }
    device.findObject(By.text(targetString("tab_home")))?.click()
    device.waitForIdle()
}

/** Opens app settings and the theme page, scrolls it, then returns to the main page. */
fun MacrobenchmarkScope.visitSettings() {
    val settings = device.wait(Until.findObject(By.desc(targetString("app_settings"))), WaitMillis) ?: return
    settings.click()
    val theme = device.wait(Until.findObject(By.text(targetString("theme_settings"))), WaitMillis)
    if (theme != null) {
        theme.click()
        device.waitForIdle()
        val x = device.displayWidth / 2
        val top = device.displayHeight / 4
        val bottom = device.displayHeight * 3 / 4
        repeat(2) {
            device.swipe(x, bottom, x, top, SwipeSteps)
            device.waitForIdle()
        }
        device.swipe(x, top, x, bottom, SwipeSteps)
        device.waitForIdle()
        device.pressBack()
        device.waitForIdle()
    }
    device.pressBack()
    device.waitForIdle()
}
