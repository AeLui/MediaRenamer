package com.mediarenamer.ui;

import static org.junit.jupiter.api.Assertions.assertEquals;

import com.mediarenamer.app.I18n;
import com.mediarenamer.rename.History;

import java.util.LinkedHashMap;
import java.util.Locale;
import java.util.Map;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

/** Text shown after undoing renames from the history window. */
class HistoryRevertMessageTest {

    @BeforeEach
    void english() {
        I18n.setLocale(Locale.ENGLISH);
    }

    @Test
    void onlyTheCountWhenAllWentWell() {
        assertEquals("2 of 2 renames undone.", HistoryDialog.resultMessage(2, 2, Map.of()));
    }

    @Test
    void failuresNameFileAndReason() {
        Map<History.Element, String> failed = new LinkedHashMap<>();
        failed.put(new History.Element("dir", "a.mkv", "Movie A.mkv"), "first reason");
        failed.put(new History.Element("dir", "b.mkv", "sub/Movie B.mkv"), "second reason");

        assertEquals("1 of 3 renames undone.\n\nNot undone:\nMovie A.mkv: first reason\nMovie B.mkv: second reason",
                HistoryDialog.resultMessage(1, 3, failed));
    }
}
