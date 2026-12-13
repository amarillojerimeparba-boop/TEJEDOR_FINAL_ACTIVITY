package com.example.tejedor_final_activity;

import android.os.Bundle;
import android.text.TextUtils;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ArrayAdapter;
import android.widget.Button;
import android.widget.EditText;
import android.widget.ImageButton;
import android.widget.ListView;
import android.widget.TextView;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.appcompat.app.AlertDialog;
import androidx.appcompat.app.AppCompatActivity;

import com.google.firebase.database.DataSnapshot;
import com.google.firebase.database.DatabaseError;
import com.google.firebase.database.DatabaseReference;
import com.google.firebase.database.FirebaseDatabase;
import com.google.firebase.database.ValueEventListener;

import java.util.ArrayList;
import java.util.List;

public class MainActivity extends AppCompatActivity {

    private EditText etTitle, etNote;
    private Button btnSave, btnLoad;
    private ListView listViewEntries;
    private TextView tvStatus;

    private DatabaseReference entriesRef;
    private final List<Entry> entryList = new ArrayList<>();
    private EntryAdapter adapter;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_main);

        // Initialize Firebase Realtime Database reference
        entriesRef = FirebaseDatabase.getInstance().getReference("entries");

        // Bind views
        etTitle = findViewById(R.id.etTitle);
        etNote = findViewById(R.id.etNote);
        btnSave = findViewById(R.id.btnSave);
        btnLoad = findViewById(R.id.btnLoad);
        listViewEntries = findViewById(R.id.listViewEntries);
        tvStatus = findViewById(R.id.tvStatus);

        // Set up ListView adapter
        adapter = new EntryAdapter(entryList);
        listViewEntries.setAdapter(adapter);

        btnSave.setOnClickListener(v -> saveEntry());
        btnLoad.setOnClickListener(v -> loadEntries());
    }

    private void saveEntry() {
        String title = etTitle.getText().toString().trim();
        String note = etNote.getText().toString().trim();

        // Validate both fields are non-empty
        if (TextUtils.isEmpty(title)) {
            etTitle.setError("Please enter a title");
            etTitle.requestFocus();
            Toast.makeText(this, "Both fields are required.", Toast.LENGTH_SHORT).show();
            return;
        }

        if (TextUtils.isEmpty(note)) {
            etNote.setError("Please enter details");
            etNote.requestFocus();
            Toast.makeText(this, "Both fields are required.", Toast.LENGTH_SHORT).show();
            return;
        }

        String pushKey = entriesRef.push().getKey();
        if (pushKey == null) {
            Toast.makeText(this, "Failed to generate record ID.", Toast.LENGTH_SHORT).show();
            return;
        }

        Entry newEntry = new Entry(pushKey, title, note);

        btnSave.setEnabled(false);
        entriesRef.child(pushKey).setValue(newEntry)
                .addOnSuccessListener(unused -> {
                    btnSave.setEnabled(true);
                    etTitle.setText("");
                    etNote.setText("");
                    etTitle.clearFocus();
                    etNote.clearFocus();
                    tvStatus.setText("Saved! Tap 'Load Entries' to refresh the list.");
                    Toast.makeText(MainActivity.this, "Entry saved to Firebase!", Toast.LENGTH_SHORT).show();
                })
                .addOnFailureListener(e -> {
                    btnSave.setEnabled(true);
                    tvStatus.setText("Save failed: " + e.getMessage());
                    Toast.makeText(MainActivity.this, "Failed to save: " + e.getMessage(), Toast.LENGTH_LONG).show();
                });
    }

    private void loadEntries() {
        btnLoad.setEnabled(false);
        tvStatus.setText("Loading entries from Firebase...");

        entriesRef.addListenerForSingleValueEvent(new ValueEventListener() {
            @Override
            public void onDataChange(@NonNull DataSnapshot snapshot) {
                btnLoad.setEnabled(true);
                entryList.clear();

                if (!snapshot.exists() || !snapshot.hasChildren()) {
                    adapter.notifyDataSetChanged();
                    tvStatus.setText("No saved records found in the database.");
                    Toast.makeText(MainActivity.this, "No records to display.", Toast.LENGTH_SHORT).show();
                    return;
                }

                for (DataSnapshot child : snapshot.getChildren()) {
                    Entry item = child.getValue(Entry.class);
                    if (item != null) {
                        entryList.add(item);
                    }
                }

                adapter.notifyDataSetChanged();
                tvStatus.setText("Showing " + entryList.size() + " saved record(s).");
                Toast.makeText(MainActivity.this, "Loaded " + entryList.size() + " entries.", Toast.LENGTH_SHORT).show();
            }

            @Override
            public void onCancelled(@NonNull DatabaseError error) {
                btnLoad.setEnabled(true);
                tvStatus.setText("Error loading records: " + error.getMessage());
                Toast.makeText(MainActivity.this, "Failed to load entries: " + error.getMessage(), Toast.LENGTH_LONG).show();
            }
        });
    }

    private void showEditDialog(Entry entry) {
        if (entry == null || entry.getId() == null) return;

        View dialogView = LayoutInflater.from(this).inflate(R.layout.dialog_edit_entry, null);
        EditText etEditTitle = dialogView.findViewById(R.id.etEditTitle);
        EditText etEditNote = dialogView.findViewById(R.id.etEditNote);

        etEditTitle.setText(entry.getTitle());
        etEditNote.setText(entry.getNote());

        new AlertDialog.Builder(this)
                .setTitle("Edit Entry")
                .setView(dialogView)
                .setPositiveButton("Update", (dialog, which) -> {
                    String updatedTitle = etEditTitle.getText().toString().trim();
                    String updatedNote = etEditNote.getText().toString().trim();

                    if (TextUtils.isEmpty(updatedTitle) || TextUtils.isEmpty(updatedNote)) {
                        Toast.makeText(MainActivity.this, "Both fields are required.", Toast.LENGTH_SHORT).show();
                        return;
                    }

                    updateEntryInFirebase(entry, updatedTitle, updatedNote);
                })
                .setNegativeButton("Cancel", null)
                .show();
    }

    private void updateEntryInFirebase(Entry entry, String newTitle, String newNote) {
        entry.setTitle(newTitle);
        entry.setNote(newNote);

        entriesRef.child(entry.getId()).setValue(entry)
                .addOnSuccessListener(unused -> {
                    adapter.notifyDataSetChanged();
                    tvStatus.setText("Entry updated successfully!");
                    Toast.makeText(MainActivity.this, "Entry updated!", Toast.LENGTH_SHORT).show();
                })
                .addOnFailureListener(e -> {
                    tvStatus.setText("Update failed: " + e.getMessage());
                    Toast.makeText(MainActivity.this, "Failed to update: " + e.getMessage(), Toast.LENGTH_LONG).show();
                });
    }

    private void showDeleteConfirmationDialog(Entry entry) {
        if (entry == null || entry.getId() == null) return;

        new AlertDialog.Builder(this)
                .setTitle("Delete Entry")
                .setMessage("Are you sure you want to delete '" + entry.getTitle() + "'?")
                .setPositiveButton("Delete", (dialog, which) -> deleteEntryFromFirebase(entry))
                .setNegativeButton("Cancel", null)
                .show();
    }

    private void deleteEntryFromFirebase(Entry entry) {
        entriesRef.child(entry.getId()).removeValue()
                .addOnSuccessListener(unused -> {
                    entryList.remove(entry);
                    adapter.notifyDataSetChanged();
                    tvStatus.setText("Entry deleted successfully!");
                    Toast.makeText(MainActivity.this, "Entry deleted!", Toast.LENGTH_SHORT).show();
                })
                .addOnFailureListener(e -> {
                    tvStatus.setText("Delete failed: " + e.getMessage());
                    Toast.makeText(MainActivity.this, "Failed to delete: " + e.getMessage(), Toast.LENGTH_LONG).show();
                });
    }

    private class EntryAdapter extends ArrayAdapter<Entry> {

        EntryAdapter(List<Entry> items) {
            super(MainActivity.this, R.layout.item_entry_row, items);
        }

        @NonNull
        @Override
        public View getView(int position, @Nullable View convertView, @NonNull ViewGroup parent) {
            View rowView = convertView;
            if (rowView == null) {
                rowView = LayoutInflater.from(getContext()).inflate(R.layout.item_entry_row, parent, false);
            }

            TextView tvRowTitle = rowView.findViewById(R.id.tvRowTitle);
            TextView tvRowNote = rowView.findViewById(R.id.tvRowNote);
            ImageButton btnEdit = rowView.findViewById(R.id.btnEdit);
            ImageButton btnDelete = rowView.findViewById(R.id.btnDelete);

            Entry currentEntry = getItem(position);
            if (currentEntry != null) {
                tvRowTitle.setText(currentEntry.getTitle());
                tvRowNote.setText(currentEntry.getNote());

                btnEdit.setOnClickListener(v -> showEditDialog(currentEntry));
                btnDelete.setOnClickListener(v -> showDeleteConfirmationDialog(currentEntry));
            }

            return rowView;
        }
    }
}