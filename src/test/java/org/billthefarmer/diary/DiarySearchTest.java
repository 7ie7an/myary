package org.billthefarmer.diary;

import org.junit.Rule;
import org.junit.Test;
import org.junit.rules.TemporaryFolder;

import java.io.File;
import java.io.FileWriter;
import java.io.IOException;
import java.util.Calendar;
import java.util.GregorianCalendar;
import java.util.List;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

public class DiarySearchTest
{
    @Rule
    public TemporaryFolder temporaryFolder = new TemporaryFolder();

    @Test
    public void findsTxtAndMarkdownEntriesCaseInsensitivelyNewestFirst()
        throws IOException
    {
        File home = temporaryFolder.newFolder("Diary");
        writeEntry(home, "2024", "02", "03.txt", "A quiet afternoon.");
        writeEntry(home, "2025", "11", "27.md", "A QUIET evening.");
        writeEntry(home, "2025", "11", "28.csv", "A quiet, but not a diary entry.");

        List<DiarySearch.Result> results = DiarySearch.find(home, "quiet");

        assertEquals(2, results.size());
        assertEquals("27.md", results.get(0).file.getName());
        assertEquals("03.txt", results.get(1).file.getName());
        assertTrue(results.get(0).snippet.contains("A QUIET evening."));
        assertEquals(timestamp(2025, Calendar.NOVEMBER, 27), results.get(0).date);
    }

    @Test
    public void treatsQueryAsLiteralInsteadOfRegularExpression() throws IOException
    {
        File home = temporaryFolder.newFolder("Diary");
        writeEntry(home, "2025", "01", "02.txt", "Use [a+b].");
        writeEntry(home, "2025", "01", "03.txt", "Use aab instead.");
        writeEntry(home, "2025", "01", "04.txt", "Use a+b literally.");

        List<DiarySearch.Result> bracketQuery = DiarySearch.find(home, "[a+b]");
        List<DiarySearch.Result> plusQuery = DiarySearch.find(home, "a+b");

        assertEquals(1, bracketQuery.size());
        assertTrue(bracketQuery.get(0).snippet.contains("[a+b]"));
        assertEquals(2, plusQuery.size());
        assertEquals("04.txt", plusQuery.get(0).file.getName());
        assertEquals("02.txt", plusQuery.get(1).file.getName());
    }

    @Test
    public void emptyAndUnmatchedQueriesReturnNoResults() throws IOException
    {
        File home = temporaryFolder.newFolder("Diary");
        writeEntry(home, "2025", "01", "02.txt", "Some diary text.");

        assertTrue(DiarySearch.find(home, "").isEmpty());
        assertTrue(DiarySearch.find(home, "   ").isEmpty());
        assertTrue(DiarySearch.find(home, "missing").isEmpty());
        assertTrue(DiarySearch.find(new File(home, "absent"), "text").isEmpty());
    }

    @Test
    public void snippetsIncludeMatchAndStayWithinConfiguredLimit() throws IOException
    {
        File home = temporaryFolder.newFolder("Diary");
        StringBuilder line = new StringBuilder();
        for (int i = 0; i < 80; i++)
            line.append('x');
        line.append("needle");
        for (int i = 0; i < 250; i++)
            line.append('y');
        writeEntry(home, "2025", "03", "12.md", line.toString());

        List<DiarySearch.Result> results = DiarySearch.find(home, "needle");

        assertEquals(1, results.size());
        assertTrue(results.get(0).snippet.contains("needle"));
        assertTrue(results.get(0).snippet.length() <= 162);
        assertTrue(results.get(0).snippet.startsWith("…"));
        assertTrue(results.get(0).snippet.endsWith("…"));
    }

    @Test
    public void ignoresInvalidCalendarDates() throws IOException
    {
        File home = temporaryFolder.newFolder("Diary");
        writeEntry(home, "2025", "02", "30.txt", "needle");
        writeEntry(home, "2025", "02", "28.txt", "needle");

        List<DiarySearch.Result> results = DiarySearch.find(home, "needle");

        assertEquals(1, results.size());
        assertEquals("28.txt", results.get(0).file.getName());
    }

    @Test
    public void onlyReturnsOneResultPerMatchingEntry() throws IOException
    {
        File home = temporaryFolder.newFolder("Diary");
        writeEntry(home, "2025", "04", "05.txt", "match here and match again");

        List<DiarySearch.Result> results = DiarySearch.find(home, "match");

        assertEquals(1, results.size());
        assertFalse(results.get(0).snippet.isEmpty());
    }

    private static long timestamp(int year, int month, int day)
    {
        Calendar date = new GregorianCalendar(year, month, day);
        return date.getTimeInMillis();
    }

    private static void writeEntry(File home, String year, String month,
                                   String name, String content) throws IOException
    {
        File folder = new File(new File(home, year), month);
        assertTrue(folder.mkdirs() || folder.isDirectory());
        try (FileWriter writer = new FileWriter(new File(folder, name)))
        {
            writer.write(content);
        }
    }
}
