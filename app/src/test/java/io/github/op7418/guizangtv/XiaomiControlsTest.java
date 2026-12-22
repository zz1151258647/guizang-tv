package io.github.op7418.guizangtv;

import org.junit.Test;
import static org.junit.Assert.*;

public class XiaomiControlsTest {
    @Test public void supportsMtsu0AndMffu0Only() {
        assertTrue(XiaomiControls.isSupportedModel("MiTV-MTSU0"));
        assertTrue(XiaomiControls.isSupportedModel("MiTV-MFFU0"));
        assertFalse(XiaomiControls.isSupportedModel("MiTV-OTHER"));
        assertFalse(XiaomiControls.isSupportedModel(""));
        assertFalse(XiaomiControls.isSupportedModel(null));
    }

    @Test public void bootStartSupportsMtsu0AndMffu0Only() {
        assertTrue(XiaomiControls.isBootStartSupportedModel("MiTV-MTSU0"));
        assertTrue(XiaomiControls.isBootStartSupportedModel("MiTV-MFFU0"));
        assertFalse(XiaomiControls.isBootStartSupportedModel("MiTV-OTHER"));
        assertFalse(XiaomiControls.isBootStartSupportedModel(""));
        assertFalse(XiaomiControls.isBootStartSupportedModel(null));
    }
}
