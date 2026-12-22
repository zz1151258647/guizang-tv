package io.github.op7418.guizangtv;

import org.junit.Test;
import static org.junit.Assert.*;

public class HomeItemsTest {
    @Test public void defaultsContainSevenItemsInExpectedOrder() {
        String[] expectedIds = {
                "hdmi:2",
                "com.visionmpv.tv",
                "dev.frost819.newbv",
                "com.github.mytv.dv",
                "com.gitv.dvb.live",
                "com.mitv.tvhome",
                "com.github.metacubex.clash.meta"
        };
        String[] expectedLabels = {
                "PlayStation 5",
                "视界",
                "B站",
                "抖音",
                "宽带电视",
                "小米桌面",
                "Clash"
        };
        assertArrayEquals(expectedIds, HomeItems.DEFAULTS);
        assertArrayEquals(expectedLabels, HomeItems.DEFAULT_LABELS);
        for (String id : HomeItems.DEFAULTS) {
            assertTrue("Expected valid id: " + id, HomeItems.validId(id));
        }
    }

    @Test public void invalidIdsAreRejected() {
        assertFalse(HomeItems.validId(""));
        assertFalse(HomeItems.validId("hdmi:3"));
        assertFalse(HomeItems.validId("singleword"));
        assertFalse(HomeItems.validId("com.example..app"));
    }
}
