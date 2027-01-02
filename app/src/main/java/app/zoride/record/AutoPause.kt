package app.zoride.record



/** Lassú haladásnál szünet, induláskor folytatás; a kézi szünetet nem oldja fel. */
class AutoPause {
    var paused = false
        private set
    private var slow = 0
    private var fast = 0

    /** [kmh] az aktuális sebesség, [limit] a beállított határ. Igaz, ha most kell szünetet váltani. */
    fun step(kmh: Double, limit: Int, recordingPaused: Boolean): Boolean {
        if (limit <= 0 || (recordingPaused && !paused)) return false
        slow = if (kmh < limit) slow + 1 else 0
        fast = if (kmh > limit + 0.5) fast + 1 else 0
        val change = if (paused) fast >= 2 else slow >= 4
        if (change) {
            paused = !paused
            slow = 0
            fast = 0
        }
        return change
    }

    fun reset() {
        paused = false
        slow = 0
        fast = 0
    }
}
