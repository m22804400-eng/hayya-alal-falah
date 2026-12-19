package com.hayyalasalah.azkar

import com.hayyalasalah.azkar.SabhaFlow.State
import org.junit.Assert.assertEquals
import org.junit.Test

class SabhaFlowTest {
    @Test fun fullSequenceIs99PlusTamam() {
        var s = State(0, 0)
        val events = mutableListOf<SabhaFlow.Event>()
        var taps = 0
        while (true) {
            val st = SabhaFlow.tap(s, 33, auto = true)
            taps++
            st.event?.let { events += it }
            s = st.state
            if (st.event == SabhaFlow.Event.Done) break
        }
        assertEquals(100, taps)
        assertEquals(
            listOf(SabhaFlow.Event.Advanced(0, 1), SabhaFlow.Event.Advanced(1, 2), SabhaFlow.Event.Tamam, SabhaFlow.Event.Done),
            events,
        )
        // بعد «تمّت» الضغطة الجاية بتبدأ من سبحان الله
        assertEquals(State(0, 1), SabhaFlow.tap(s, 33, true).state)
    }

    @Test fun noAutoWith100OrOffOrOtherPhrase() {
        assertEquals(State(0, 1), SabhaFlow.tap(State(0, 33), 33, auto = false).state)
        assertEquals(State(0, 34), SabhaFlow.tap(State(0, 33), 100, auto = true).state)
        assertEquals(State(4, 1), SabhaFlow.tap(State(4, 33), 33, auto = true).state)
        assertEquals(State(0, 8), SabhaFlow.tap(State(0, 7), 0, auto = true).state)
    }
}
