////////////////////////////////////////////////////////////////////////////////
//
//  Myary - Search diary entries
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

import android.Manifest;
import android.app.Activity;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.PackageManager;
import android.content.res.Configuration;
import android.os.Build;
import android.os.Bundle;
import android.os.Environment;
import android.preference.PreferenceManager;
import android.text.Editable;
import android.text.TextWatcher;
import android.view.View;
import android.view.inputmethod.InputMethodManager;
import android.widget.ArrayAdapter;
import android.widget.EditText;
import android.widget.ListView;
import android.widget.TextView;

import java.io.File;
import java.text.DateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.List;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.atomic.AtomicInteger;

// Search
@SuppressWarnings("deprecation")
public class Search extends Activity
{
    public final static String RESULT_DATE = "result_date";

    private EditText queryView;
    private ListView resultsView;
    private TextView resultCountView;
    private TextView emptyView;
    private ResultsAdapter adapter;
    private ExecutorService executor;
    private final AtomicInteger searchNumber = new AtomicInteger();
    private File home;
    private static final int REQUEST_SEARCH_PERMISSION = 1;

    private static class SearchResult
    {
        final long date;
        final String dateText;
        final String snippet;

        SearchResult(long date, String dateText, String snippet)
        {
            this.date = date;
            this.dateText = dateText;
            this.snippet = snippet;
        }
    }

    private class ResultsAdapter extends ArrayAdapter<SearchResult>
    {
        ResultsAdapter()
        {
            super(Search.this, android.R.layout.simple_list_item_2,
                  android.R.id.text1, new ArrayList<>());
        }

        @Override
        public View getView(int position, View convertView,
                            android.view.ViewGroup parent)
        {
            View row = super.getView(position, convertView, parent);
            SearchResult result = getItem(position);
            TextView title = row.findViewById(android.R.id.text1);
            TextView summary = row.findViewById(android.R.id.text2);
            title.setText(result.dateText);
            summary.setText(result.snippet);
            return row;
        }
    }

    @Override
    protected void onCreate(Bundle savedInstanceState)
    {
        super.onCreate(savedInstanceState);

        SharedPreferences preferences =
            PreferenceManager.getDefaultSharedPreferences(this);
        int theme = Integer.parseInt(preferences.getString(
            Settings.PREF_THEME, "0"));
        int night = getResources().getConfiguration().uiMode &
            Configuration.UI_MODE_NIGHT_MASK;
        if (theme == Diary.LIGHT ||
            (theme == Diary.SYSTEM && night == Configuration.UI_MODE_NIGHT_NO))
            setTheme(R.style.AppTheme);
        else
            setTheme(R.style.AppDarkTheme);

        setContentView(R.layout.search);
        getActionBar().setDisplayHomeAsUpEnabled(true);
        setTitle(R.string.searchEntries);

        queryView = findViewById(R.id.search_query);
        resultsView = findViewById(R.id.search_results);
        resultCountView = findViewById(R.id.search_count);
        emptyView = findViewById(R.id.search_empty);
        adapter = new ResultsAdapter();
        resultsView.setAdapter(adapter);
        resultsView.setEmptyView(emptyView);
        executor = Executors.newSingleThreadExecutor();

        String folder = preferences.getString(Settings.PREF_FOLDER, Diary.DIARY);
        if (folder == null || folder.isEmpty())
            folder = Diary.DIARY;
        File selected = new File(folder);
        home = selected.isAbsolute() && selected.isDirectory() && selected.canRead() ?
            selected : new File(Environment.getExternalStorageDirectory(), folder);

        resultsView.setOnItemClickListener((parent, view, position, id) ->
        {
            SearchResult result = adapter.getItem(position);
            Intent data = new Intent();
            data.putExtra(RESULT_DATE, result.date);
            setResult(RESULT_OK, data);
            hideKeyboard();
            finish();
        });

        queryView.addTextChangedListener(new TextWatcher()
        {
            @Override
            public void beforeTextChanged(CharSequence s, int start,
                                          int count, int after) {}

            @Override
            public void onTextChanged(CharSequence s, int start,
                                      int before, int count)
            {
                preferences.edit().putString(Settings.PREF_SEARCH_QUERY,
                                              s.toString()).apply();
                search(s.toString());
            }

            @Override
            public void afterTextChanged(Editable s) {}
        });

        queryView.setText(preferences.getString(Settings.PREF_SEARCH_QUERY, ""));
        queryView.setSelection(queryView.length());
        queryView.requestFocus();
        queryView.post(() ->
        {
            InputMethodManager manager = (InputMethodManager)
                getSystemService(Context.INPUT_METHOD_SERVICE);
            if (manager != null)
                manager.showSoftInput(queryView, InputMethodManager.SHOW_IMPLICIT);
        });
    }

    private void search(String query)
    {
        final int request = searchNumber.incrementAndGet();
        adapter.clear();
        resultCountView.setVisibility(View.GONE);
        if (query.trim().isEmpty())
        {
            emptyView.setText(R.string.searchPrompt);
            return;
        }

        emptyView.setText(R.string.searching);
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M &&
            Build.VERSION.SDK_INT < Build.VERSION_CODES.R &&
            checkSelfPermission(Manifest.permission.READ_EXTERNAL_STORAGE) !=
                PackageManager.PERMISSION_GRANTED)
        {
            requestPermissions(new String[]
                {Manifest.permission.READ_EXTERNAL_STORAGE,
                 Manifest.permission.WRITE_EXTERNAL_STORAGE},
                REQUEST_SEARCH_PERMISSION);
            emptyView.setText(R.string.searchPermissionRequired);
            return;
        }

        executor.execute(() ->
        {
            List<DiarySearch.Result> matches = DiarySearch.find(home, query);
            DateFormat dateFormat = DateFormat.getDateInstance(DateFormat.MEDIUM);
            List<SearchResult> results = new ArrayList<>();
            for (DiarySearch.Result match : matches)
            {
                if (request != searchNumber.get())
                    return;
                results.add(new SearchResult(match.date,
                    dateFormat.format(new Date(match.date)), match.snippet));
            }

            runOnUiThread(() ->
            {
                if (request != searchNumber.get())
                    return;
                adapter.clear();
                adapter.addAll(results);
                if (results.isEmpty())
                {
                    resultCountView.setVisibility(View.GONE);
                    emptyView.setText(R.string.noSearchResults);
                }
                else
                {
                    resultCountView.setText(getResources().getQuantityString(
                        R.plurals.searchResultCount, results.size(), results.size()));
                    resultCountView.setVisibility(View.VISIBLE);
                    emptyView.setText(R.string.searchPrompt);
                }
            });
        });
    }

    private void hideKeyboard()
    {
        InputMethodManager manager = (InputMethodManager)
            getSystemService(Context.INPUT_METHOD_SERVICE);
        if (manager != null)
            manager.hideSoftInputFromWindow(queryView.getWindowToken(), 0);
    }

    @Override
    public boolean onOptionsItemSelected(android.view.MenuItem item)
    {
        if (item.getItemId() == android.R.id.home)
        {
            hideKeyboard();
            finish();
            return true;
        }
        return super.onOptionsItemSelected(item);
    }

    @Override
    protected void onDestroy()
    {
        searchNumber.incrementAndGet();
        super.onDestroy();
        if (executor != null)
            executor.shutdownNow();
    }

    @Override
    public void onRequestPermissionsResult(int requestCode, String[] permissions,
                                           int[] grantResults)
    {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults);
        if (requestCode == REQUEST_SEARCH_PERMISSION && grantResults.length > 0 &&
            grantResults[0] == PackageManager.PERMISSION_GRANTED)
            search(queryView.getText().toString());
    }
}
