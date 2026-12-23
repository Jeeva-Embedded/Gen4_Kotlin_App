package com.gen4.spinning.core.logging

import kotlinx.coroutines.delay

// The board sends one status frame every 500 ms, for the selected page only.
private const val PAGE_DWELL_MS = 550L

/**
 * Collects every motor's values for the CSV log. The board reports one page at a time, so the page
 * on screen gets every second turn; otherwise it would only update once per full round of motors.
 */
suspend fun pollPagesForLog(
    motors: List<UByte>,
    visiblePage: () -> UByte?,
    paused: () -> Boolean,
    request: (UByte) -> Unit,
) {
    while (true) {
        for (motorId in motors) {
            if (paused()) break
            val visible = visiblePage()
            if (motorId == visible) continue
            request(motorId)
            delay(PAGE_DWELL_MS)
            if (visible != null && !paused()) {
                visiblePage()?.let(request)
                delay(PAGE_DWELL_MS)
            }
        }
        if (paused()) delay(500)
    }
}
