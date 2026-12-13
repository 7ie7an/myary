////////////////////////////////////////////////////////////////////////////////
//
//  Myary - Search diary entry files
//
//  Copyright (C) 2026 Myary contributors
//
//  This program is free software: you can redistribute it and/or modify
//  it under the terms of the GNU General Public License as published by
//  the Free Software Foundation, either version 3 of the License, or
//  (at your option) any later version.
//
//  This program is distributed in the hope that it will be useful,
//  but WITHOUT ANY WARRANTY; without even the implied warranty of
//  MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE.  See the
//  GNU General Public License for more details.
//
//  You should have received a copy of the GNU General Public License
//  along with this program.  If not, see <http://www.gnu.org/licenses/>.
//
///////////////////////////////////////////////////////////////////////////////

package org.billthefarmer.diary;

import java.io.BufferedReader;
import java.io.File;
import java.io.FileReader;
import java.io.IOException;
import java.util.ArrayList;
import java.util.Calendar;
import java.util.Collections;
import java.util.Comparator;
import java.util.GregorianCalendar;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Searches dated diary files without depending on Android UI classes. */
public final class DiarySearch
{
    private static final Pattern ENTRY_NAME = Pattern.compile("[0-9]{2}\\.(txt|md)");
    private static final int CONTEXT_BEFORE = 48;
    private static final int MAX_SNIPPET_LENGTH = 160;

    private DiarySearch() {}

    public static final class Result
    {
        public final File file;
        public final long date;
        public final String snippet;

        private Result(File file, long date, String snippet)
        {
            this.file = file;
            this.date = date;
            this.snippet = snippet;
        }
    }

    /**
     * Find entries containing the query, newest first. Search terms are literal
     * and case-insensitive. An empty query produces no results.
     */
    public static List<Result> find(File diaryFolder, String query)
    {
        List<Result> results = new ArrayList<>();
        if (diaryFolder == null || query == null || query.trim().isEmpty() ||
            !diaryFolder.isDirectory())
            return results;

        Pattern pattern = Pattern.compile(Pattern.quote(query),
            Pattern.CASE_INSENSITIVE | Pattern.UNICODE_CASE);
        searchDirectory(diaryFolder, pattern, results);
        Collections.sort(results, Comparator.comparingLong(
            (Result result) -> result.date).reversed());
        return results;
    }

    private static void searchDirectory(File directory, Pattern pattern,
                                        List<Result> results)
    {
        File[] children = directory.listFiles();
        if (children == null)
            return;

        for (File child : children)
        {
            if (child.isDirectory())
            {
                searchDirectory(child, pattern, results);
            }
            else if (child.isFile() && ENTRY_NAME.matcher(child.getName()).matches())
            {
                searchFile(child, pattern, results);
            }
        }
    }

    private static void searchFile(File file, Pattern pattern,
                                   List<Result> results)
    {
        StringBuilder content = new StringBuilder();
        try (BufferedReader reader = new BufferedReader(new FileReader(file)))
        {
            String line;
            while ((line = reader.readLine()) != null)
            {
                content.append(line).append('\n');
            }
        }
        catch (IOException e)
        {
            return;
        }

        Matcher matcher = pattern.matcher(content);
        if (!matcher.find())
            return;

        int start = content.lastIndexOf("\n", matcher.start()) + 1;
        int end = content.indexOf("\n", matcher.end());
        if (end < 0)
            end = content.length();
        if (start < matcher.start() - CONTEXT_BEFORE)
            start = matcher.start() - CONTEXT_BEFORE;
        if (end > start + MAX_SNIPPET_LENGTH)
            end = start + MAX_SNIPPET_LENGTH;

        String snippet = content.substring(start, end).trim();
        if (start > 0)
            snippet = "…" + snippet;
        if (end < content.length())
            snippet += "…";

        long timestamp = parseDate(file);
        if (timestamp >= 0)
            results.add(new Result(file, timestamp, snippet));
    }

    private static long parseDate(File file)
    {
        File month = file.getParentFile();
        File year = month == null ? null : month.getParentFile();
        if (year == null)
            return -1;

        try
        {
            int day = Integer.parseInt(file.getName().substring(0, 2));
            int monthNumber = Integer.parseInt(month.getName());
            int yearNumber = Integer.parseInt(year.getName());
            Calendar date = new GregorianCalendar(yearNumber, monthNumber - 1, day);
            if (date.get(Calendar.YEAR) != yearNumber ||
                date.get(Calendar.MONTH) != monthNumber - 1 ||
                date.get(Calendar.DAY_OF_MONTH) != day)
                return -1;
            return date.getTimeInMillis();
        }
        catch (NumberFormatException e)
        {
            return -1;
        }
    }
}
