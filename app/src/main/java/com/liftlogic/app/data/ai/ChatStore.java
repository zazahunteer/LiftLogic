package com.liftlogic.app.data.ai;

import org.json.JSONArray;

import java.io.File;
import java.io.FileOutputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.List;

/**
 * Keeps one user's chat with the coach in a private file on the phone, so a
 * question is not lost when the app closes or the internet drops. Each user
 * has their own folder; the chat is not uploaded anywhere.
 */
public class ChatStore {

    /** Older messages are dropped from the file; the coach only ever needs the recent ones. */
    static final int MAX_STORED = 100;

    private final File file;

    public ChatStore(File userFolder) {
        this.file = new File(userFolder, "chat.json");
    }

    public List<ChatMessage> load() {
        List<ChatMessage> messages = new ArrayList<>();
        if (!file.exists()) {
            return messages;
        }
        try {
            JSONArray array = new JSONArray(new String(Files.readAllBytes(file.toPath()), StandardCharsets.UTF_8));
            for (int i = 0; i < array.length(); i++) {
                messages.add(ChatMessage.fromJson(array.getJSONObject(i)));
            }
        } catch (Exception broken) {
            // A broken file starts a new chat instead of crashing the screen.
        }
        return messages;
    }

    public void save(List<ChatMessage> messages) {
        try {
            JSONArray array = new JSONArray();
            for (ChatMessage message : messages.subList(Math.max(0, messages.size() - MAX_STORED), messages.size())) {
                array.put(message.toJson());
            }
            File folder = file.getParentFile();
            if (folder != null && !folder.exists() && !folder.mkdirs()) {
                return;
            }
            // Written to a new file first, so a crash in the middle never leaves half a chat.
            File temporary = new File(file.getPath() + ".tmp");
            try (FileOutputStream out = new FileOutputStream(temporary)) {
                out.write(array.toString().getBytes(StandardCharsets.UTF_8));
            }
            if (!temporary.renameTo(file)) {
                Files.copy(temporary.toPath(), file.toPath(), StandardCopyOption.REPLACE_EXISTING);
                temporary.delete();
            }
        } catch (Exception notSaved) {
            // The chat stays on the screen; only the copy on disk is older.
        }
    }

    public void clear() {
        file.delete();
    }
}
