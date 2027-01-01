package com.mediarenamer.rename.match;

import com.mediarenamer.app.Logging;
import com.mediarenamer.media.MediaDetection;
import com.mediarenamer.web.WebRequest;

import org.w3c.dom.Element;
import org.w3c.dom.Node;
import org.w3c.dom.Text;

import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.util.HashMap;
import java.util.Map;
import java.util.Optional;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Explicit TheTVDB / TheMovieDB series ids: "{tvdb-305288}" or "[tmdbid=70523]" in the file or folder name, or the
 * tvshow.nfo of the series folder. Use one instance per run: each folder's tvshow.nfo is read once.
 */
public final class SeriesIds {

    private static final Pattern ID_DIGITS = Pattern.compile("\\d{1,9}");
    /** A tvshow.nfo of this size or larger is ignored. */
    private static final int MAX_NFO = 1_000_000;

    /** "tvdb", "tmdb" or null when the provider has no ids. */
    private final String type;
    private final Map<File, Optional<Integer>> nfoIds = new HashMap<>();

    public SeriesIds(String providerIdentifier) {
        this.type = switch (providerIdentifier) {
            case "TheTVDB" -> "tvdb";
            case "TheMovieDB::TV" -> "tmdb";
            default -> null;
        };
    }

    /**
     * Id of the series of the file, or null. The file name comes first, then the parent folders upwards until the
     * series folder (the first one that is not a season or generic folder): its name and then its tvshow.nfo. A
     * generic name directly above a season folder may be a series ("Complete Savages"): its tvshow.nfo is checked too,
     * and the walk goes on when it has no id.
     */
    public Integer find(File f) {
        if (type == null) {
            return null;
        }
        // a relative path ("-rename .") does not name the folders above it
        f = f.toPath().toAbsolutePath().normalize().toFile();
        Integer id = inName(f.getName());
        boolean aboveSeason = false;
        for (File p = f.getParentFile(); id == null && p != null; p = p.getParentFile()) {
            String folder = p.getName();
            id = inName(folder);
            boolean season = MediaDetection.isSeasonFolder(folder);
            if (id == null && !season) {
                boolean seriesFolder = !MediaDetection.isGenericFolder(folder);
                if (seriesFolder || aboveSeason) {
                    Integer nfoId = nfoIds.computeIfAbsent(p, dir -> Optional.ofNullable(inNfo(new File(dir, "tvshow.nfo"))))
                            .orElse(null);
                    if (seriesFolder || nfoId != null) {
                        return nfoId;
                    }
                }
            }
            aboveSeason = season;
        }
        return id;
    }

    private Integer inName(String name) {
        Matcher m = MediaDetection.SERIES_ID.matcher(name);
        while (m.find()) {
            if (m.group(1).equalsIgnoreCase(type)) {
                Integer id = id(m.group(2));
                if (id != null) {
                    return id;
                }
            }
        }
        return null;
    }

    /** Only the direct children of the root count: actors have their own ids. */
    private Integer inNfo(File nfo) {
        if (!nfo.isFile()) {
            return null;
        }
        try (InputStream in = Files.newInputStream(nfo.toPath())) {
            byte[] data = in.readNBytes(MAX_NFO);
            if (data.length == MAX_NFO) {
                return null;
            }
            Element root = WebRequest.parseXml(data).getDocumentElement();
            if (!root.getTagName().equals("tvshow")) {
                return null;
            }
            Integer id = childId(root, "uniqueid");
            return id != null ? id : childId(root, type + "id");
        } catch (IOException e) {
            Logging.debug("Ignored " + nfo + ": " + e.getMessage());
            return null;
        }
    }

    /** First valid id of the children with that tag; a uniqueid must also be of the provider's type. */
    private Integer childId(Element root, String tag) {
        for (Node n = root.getFirstChild(); n != null; n = n.getNextSibling()) {
            if (n instanceof Element e && e.getTagName().equals(tag)
                    && (!tag.equals("uniqueid") || e.getAttribute("type").equals(type))) {
                Integer id = id(text(e));
                if (id != null) {
                    return id;
                }
            }
        }
        return null;
    }

    /** Own text of the element; getTextContent() recurses and a deeply nested file would overflow the stack. */
    private static String text(Element e) {
        StringBuilder sb = new StringBuilder();
        for (Node n = e.getFirstChild(); n != null; n = n.getNextSibling()) {
            if (n instanceof Text t) {
                sb.append(t.getData());
            }
        }
        return sb.toString().strip();
    }

    /** 1 to 9 digits and not 0, else null. */
    private static Integer id(String digits) {
        if (!ID_DIGITS.matcher(digits).matches()) {
            return null;
        }
        int id = Integer.parseInt(digits);
        return id > 0 ? id : null;
    }
}
