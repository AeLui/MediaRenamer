package com.mediarenamer.rename;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.fail;

import com.mediarenamer.rename.match.AutoCompleteMatcher;
import com.mediarenamer.rename.match.EpisodeListMatcher;
import com.mediarenamer.rename.match.Selector;
import com.mediarenamer.similarity.Match;
import com.mediarenamer.web.Episode;
import com.mediarenamer.web.EpisodeListProvider;
import com.mediarenamer.web.SearchResult;
import com.mediarenamer.web.SeriesInfo;
import com.mediarenamer.web.SortOrder;
import com.mediarenamer.web.WebRequest;

import java.io.File;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;

import org.junit.jupiter.api.Test;

class EpisodeListMatcherIdTest {

    private static final int DARK = 305288;

    /** One series, "Dark"; records the calls made to it. */
    private static final class FakeProvider implements EpisodeListProvider {

        final List<String> calls = new ArrayList<>();
        /** Thrown by getSeries when set. */
        Exception error;
        /** Name returned by getSeries. */
        String nameById = "Dark";
        /** Ids whose episode list was asked for. */
        final List<Integer> episodeLists = new ArrayList<>();

        @Override
        public String getName() {
            return "TheTVDB";
        }

        @Override
        public String getIdentifier() {
            return "TheTVDB";
        }

        @Override
        public boolean hasSeasonSupport() {
            return true;
        }

        @Override
        public List<SearchResult> search(String query, Locale locale) {
            calls.add("search " + query);
            return List.of(new SearchResult(DARK, "Dark", null));
        }

        @Override
        public SearchResult getSeries(int id, Locale locale) throws Exception {
            calls.add("getSeries " + id);
            if (error != null) {
                throw error;
            }
            return new SearchResult(id, nameById, null);
        }

        @Override
        public List<Episode> getEpisodeList(SearchResult series, SortOrder order, Locale locale) {
            episodeLists.add(series.getId());
            SeriesInfo info = new SeriesInfo("TheTVDB", SortOrder.Airdate, locale, series.getId());
            info.setName("Dark");
            List<Episode> episodes = new ArrayList<>();
            for (int e = 1; e <= 10; e++) {
                episodes.add(new Episode("Dark", 1, e, "Title " + e, e, null, null, e, info));
            }
            return episodes;
        }

        @Override
        public SeriesInfo getSeriesInfo(SearchResult series, Locale locale) {
            throw new UnsupportedOperationException();
        }
    }

    private static final Selector NO_QUESTIONS = new Selector() {
        @Override
        public <T> T select(String query, List<String> files, List<T> options) {
            return fail("asked to select for " + query);
        }

        @Override
        public String input(String message, String initialValue) {
            return fail("asked for a name for " + initialValue);
        }
    };

    private final FakeProvider provider = new FakeProvider();

    private List<String> match(String query, boolean cancelled, String... paths) throws Exception {
        List<File> files = Arrays.stream(paths).map(File::new).toList();
        AutoCompleteMatcher.Options options = new AutoCompleteMatcher.Options(true, SortOrder.Airdate, Locale.US, NO_QUESTIONS,
                () -> cancelled, query);
        List<Match<Object, File>> matches = new EpisodeListMatcher(provider).match(files, options);
        return matches.stream().map(m -> m.getCandidate().getName() + " => " + ((Episode) m.getValue()).getEpisode()).toList();
    }

    private List<String> match(String... paths) throws Exception {
        return match(null, false, paths);
    }

    @Test
    void idSkipsSearchAndQuestion() throws Exception {
        assertEquals(List.of("Dark.S01E01.mkv => 1", "Dark.S01E02.mkv => 2"),
                match("Dark {tvdb-305288}/Dark.S01E01.mkv", "Dark {tvdb-305288}/Dark.S01E02.mkv"));
        assertEquals(List.of("getSeries 305288"), provider.calls);
    }

    @Test
    void idOfAnotherSourceSearchesByName() throws Exception {
        assertEquals(1, match("Dark {tmdb-70523} S01E01.mkv").size());
        assertEquals(List.of("search Dark"), provider.calls);
    }

    @Test
    void unknownIdFallsBackToName() throws Exception {
        provider.error = new WebRequest.HttpException(404, "Not Found");
        assertEquals(1, match("Dark {tvdb-305288} S01E01.mkv").size());
        assertEquals(List.of("getSeries 305288", "search Dark"), provider.calls);
    }

    @Test
    void unbracketedUnknownIdIsNotPartOfTheSearchedName() throws Exception {
        provider.error = new WebRequest.HttpException(404, "Not Found");
        assertEquals(1, match("Dark.tvdb-305288.S01E01.mkv").size());
        assertEquals(1, match("Dark tvdb-305288/Season 1/02.mkv").size());
        assertEquals(List.of("getSeries 305288", "search Dark", "getSeries 305288", "search Dark"), provider.calls);
    }

    @Test
    void seriesWithoutNameFallsBackToName() throws Exception {
        for (String name : new String[] { null, " " }) {
            provider.calls.clear();
            provider.nameById = name;
            assertEquals(1, match("Dark {tvdb-305288} S01E01.mkv").size());
            assertEquals(List.of("getSeries 305288", "search Dark"), provider.calls);
        }
    }

    @Test
    void otherErrorsAreNotHidden() {
        provider.error = new WebRequest.HttpException(401, "Unauthorized");
        assertThrows(WebRequest.HttpException.class, () -> match("Dark {tvdb-305288} S01E01.mkv"));
        assertEquals(List.of("getSeries 305288"), provider.calls);
    }

    @Test
    void forcedQueryWinsOverId() throws Exception {
        assertEquals(1, match("Dark", false, "Dark {tvdb-305288} S01E01.mkv").size());
        assertEquals(List.of("search Dark"), provider.calls);
    }

    @Test
    void filesWithAndWithoutIdInOneRun() throws Exception {
        assertEquals(List.of("Dark.S01E03.mkv => 3", "Dark {tvdb-305288} S01E02.mkv => 2", "Dark.S01E01.mkv => 1"),
                match("Dark.S01E03.mkv", "Dark {tvdb-305288} S01E02.mkv", "Dark.S01E01.mkv"));
        assertEquals(List.of("getSeries 305288", "search Dark"), provider.calls);
    }

    @Test
    void sameSeriesByIdAndByAnotherNameIsOneGroup() throws Exception {
        provider.nameById = "Dark (DE)";
        assertEquals(List.of("Dark {tvdb-305288} S01E01.mkv => 1", "Dark.S01E02.mkv => 2"),
                match("Dark {tvdb-305288} S01E01.mkv", "Dark.S01E02.mkv"));
        assertEquals(List.of(DARK), provider.episodeLists);
    }

    @Test
    void idDigitsAreNotAnEpisode() throws Exception {
        assertEquals(List.of("Dark {tvdb-305288} 1x02.mkv => 2"), match("Dark {tvdb-305288} 1x02.mkv"));
        assertEquals(List.of("Dark.tvdb-305288.S01E02.mkv => 2"), match("Dark.tvdb-305288.S01E02.mkv"));
        // an id is the only number of the name: it is not episode 1x05
        assertEquals(List.of(), match("Dark {tvdb-105}.mkv"));
    }

    @Test
    void cancelledBeforeIdLookup() throws Exception {
        assertEquals(List.of(), match(null, true, "Dark {tvdb-305288} S01E01.mkv"));
        assertEquals(List.of(), provider.calls);
    }
}
