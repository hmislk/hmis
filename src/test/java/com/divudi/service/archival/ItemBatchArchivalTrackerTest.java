package com.divudi.service.archival;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.divudi.core.data.dto.ArchiveResult;
import java.util.Date;
import org.junit.jupiter.api.Test;

/** The tracker keeps the last live result apart from the last dry-run result (#26893). */
class ItemBatchArchivalTrackerTest {

    private static ArchiveResult result(boolean dryRun, long startMillis, long endMillis) {
        return new ArchiveResult(dryRun, 10, dryRun ? 0 : 10, dryRun ? 0 : 1, false,
                new Date(startMillis), new Date(endMillis), dryRun ? "Dry run" : "Done");
    }

    @Test
    void dryRunAfterLiveRunKeepsLiveResult() {
        ItemBatchArchivalTracker tracker = new ItemBatchArchivalTracker();
        ArchiveResult live = result(false, 1000L, 2000L);
        ArchiveResult dry = result(true, 3000L, 4000L);

        tracker.start(10, 5);
        tracker.finish(live);
        tracker.start(10, 0);
        tracker.finish(dry);

        assertSame(live, tracker.getLastLiveResult());
        assertSame(dry, tracker.getLastDryRunResult());
        assertSame(dry, tracker.getLastResult());
        assertEquals(new Date(2000L), tracker.getLastLiveEndedAt());
        assertFalse(tracker.isRunning());
    }

    @Test
    void liveRunAfterDryRunKeepsDryRunResult() {
        ItemBatchArchivalTracker tracker = new ItemBatchArchivalTracker();
        ArchiveResult dry = result(true, 1000L, 2000L);
        ArchiveResult live = result(false, 3000L, 4000L);

        tracker.start(10, 0);
        tracker.finish(dry);
        tracker.start(10, 5);
        tracker.finish(live);

        assertSame(live, tracker.getLastLiveResult());
        assertSame(dry, tracker.getLastDryRunResult());
        assertSame(live, tracker.getLastResult());
        assertEquals(new Date(4000L), tracker.getLastLiveEndedAt());
    }

    @Test
    void newResultReplacesOnlyTheSameKind() {
        ItemBatchArchivalTracker tracker = new ItemBatchArchivalTracker();
        ArchiveResult live1 = result(false, 1000L, 2000L);
        ArchiveResult dry1 = result(true, 3000L, 4000L);
        ArchiveResult dry2 = result(true, 5000L, 6000L);
        ArchiveResult live2 = result(false, 7000L, 8000L);

        tracker.finish(live1);
        tracker.finish(dry1);
        tracker.finish(dry2);
        assertSame(live1, tracker.getLastLiveResult());
        assertSame(dry2, tracker.getLastDryRunResult());

        tracker.finish(live2);
        assertSame(live2, tracker.getLastLiveResult());
        assertSame(dry2, tracker.getLastDryRunResult());
        assertEquals(new Date(8000L), tracker.getLastLiveEndedAt());
    }

    @Test
    void startKeepsBothResultsAndClearsOnlyLastResult() {
        ItemBatchArchivalTracker tracker = new ItemBatchArchivalTracker();
        ArchiveResult live = result(false, 1000L, 2000L);
        ArchiveResult dry = result(true, 3000L, 4000L);
        tracker.finish(live);
        tracker.finish(dry);

        tracker.start(20, 5);

        assertTrue(tracker.isRunning());
        assertNull(tracker.getLastResult());
        assertSame(live, tracker.getLastLiveResult());
        assertSame(dry, tracker.getLastDryRunResult());
        assertEquals(new Date(2000L), tracker.getLastLiveEndedAt());
    }

    @Test
    void nullResultChangesNeitherKeptResult() {
        ItemBatchArchivalTracker tracker = new ItemBatchArchivalTracker();
        ArchiveResult live = result(false, 1000L, 2000L);
        ArchiveResult dry = result(true, 3000L, 4000L);
        tracker.finish(live);
        tracker.finish(dry);

        tracker.start(10, 5);
        tracker.finish(null);

        assertFalse(tracker.isRunning());
        assertNull(tracker.getLastResult());
        assertSame(live, tracker.getLastLiveResult());
        assertSame(dry, tracker.getLastDryRunResult());
    }

    @Test
    void newTrackerHasNoResults() {
        ItemBatchArchivalTracker tracker = new ItemBatchArchivalTracker();
        assertNull(tracker.getLastResult());
        assertNull(tracker.getLastLiveResult());
        assertNull(tracker.getLastDryRunResult());
        assertNull(tracker.getLastLiveEndedAt());
        assertFalse(tracker.isRunning());
    }
}
