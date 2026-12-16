package app.earheart;

import static app.earheart.Heart.State.*;
import static org.junit.Assert.*;
import org.junit.Test;

public class HeartTest {
    @Test public void recognizesOutlineAndFill() {
        assertEquals(EMPTY, Heart.classify("like", 0, 255));
        assertEquals(FULL, Heart.classify("like", 255, 255));
        assertEquals(EMPTY, Heart.classify(" 喜欢 ", 3, 156));
    }

    @Test public void unknownIconNeverEnablesToggle() {
        assertEquals(UNKNOWN, Heart.classify("like", -1, -1));
        assertEquals(UNKNOWN, Heart.classify("like", 80, 210));
        assertEquals(UNKNOWN, Heart.classify("like", 0, 0));
    }

    @Test public void neverSelectsOtherActions() {
        for (String label : new String[]{"收藏", "lyric", "喜欢的歌单", "不喜欢", "dislike", "取消收藏"}) {
            assertEquals(OTHER, Heart.classify(label, 0, 255));
        }
        assertEquals(FULL, Heart.classify("取消喜欢", 0, 255));
        assertEquals(FULL, Heart.classify("UNLIKE", 0, 255));
    }

    @Test public void confirmationRequiresSameTrackAndFullHeart() {
        assertTrue(Heart.confirmed("A", "A", FULL));
        assertFalse(Heart.confirmed("A", "B", FULL));
        assertFalse(Heart.confirmed("", "", FULL));
        assertFalse(Heart.confirmed("A", "A", EMPTY));
        assertFalse(Heart.confirmed("A", "A", UNKNOWN));
    }
}
