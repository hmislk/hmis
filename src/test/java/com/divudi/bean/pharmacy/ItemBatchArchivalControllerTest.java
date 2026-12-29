package com.divudi.bean.pharmacy;

import com.divudi.bean.RecordingFacesContext;
import com.divudi.bean.common.WebUserController;
import com.divudi.core.data.dto.ArchiveResult;
import com.divudi.service.archival.ItemBatchArchivalService;
import com.divudi.service.archival.ItemBatchArchivalTracker;
import java.lang.reflect.Field;
import java.util.Collections;
import java.util.Date;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

/** #27323: the dry-run toast shows the text of the result. */
class ItemBatchArchivalControllerTest {

    private static void inject(Object target, String field, Object value) throws Exception {
        Field f = ItemBatchArchivalController.class.getDeclaredField(field);
        f.setAccessible(true);
        f.set(target, value);
    }

    @Test
    @DisplayName("Dry run message is the result message (#27323)")
    void dryRunShowsTheResultMessage() throws Exception {
        final String message = "Dry run: 2 ItemBatch row(s) would be archived; skipped 1 batch(es)";
        ItemBatchArchivalController controller = new ItemBatchArchivalController();
        inject(controller, "archivalService", new ItemBatchArchivalService() {
            @Override
            public ArchiveResult archive(Date cutoff, int batchSize, int maxBatches, boolean dryRun) {
                return new ArchiveResult(true, 2L, 0L, 0, false, new Date(), new Date(), message);
            }
        });
        inject(controller, "tracker", new ItemBatchArchivalTracker());
        inject(controller, "webUserController", new WebUserController() {
            @Override
            public boolean isLoggedAdminOr(String privilege) {
                return true;
            }
        });
        controller.setCutoffDate(new Date(0L));
        controller.setBatchSize(10);
        controller.setMaxBatches(1);
        controller.setDryRun(true);

        RecordingFacesContext faces = new RecordingFacesContext();
        faces.install();
        try {
            controller.run();
        } finally {
            faces.uninstall();
        }

        assertEquals(Collections.singletonList(message), faces.messages);
    }
}
