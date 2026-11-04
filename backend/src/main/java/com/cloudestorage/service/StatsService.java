package com.cloudestorage.service;

import com.cloudestorage.config.AppConfig;
import com.cloudestorage.model.FileRecord;
import com.cloudestorage.model.User;
import com.cloudestorage.repository.ShareRepository;
import com.cloudestorage.util.Http;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

// statistici de utilizare pentru dashboard (toate calculate din date reale)
public class StatsService {

    private final FileService fileService;
    private final FolderService folderService;
    private final ShareRepository shares;

    public StatsService(FileService fileService, FolderService folderService, ShareRepository shares) {
        this.fileService = fileService;
        this.folderService = folderService;
        this.shares = shares;
    }

    static String category(String contentType) {
        if (contentType == null) return "Altele";
        if (contentType.startsWith("image/")) return "Imagini";
        if (contentType.startsWith("audio/") || contentType.startsWith("video/")) return "Media";
        if (contentType.startsWith("text/") || contentType.equals("application/json") || contentType.equals("application/xml")) return "Text";
        if (contentType.equals("application/pdf") || contentType.contains("officedocument") || contentType.contains("opendocument")) return "Documente";
        if (contentType.equals("application/zip") || contentType.equals("application/gzip")) return "Arhive";
        return "Altele";
    }

    public Map<String, Object> stats(User user) {
        List<FileRecord> files = fileService.listVisible(user);

        Map<String, long[]> byType = new LinkedHashMap<>();
        for (FileRecord f : files) {
            long[] acc = byType.computeIfAbsent(category(f.getContentType()), k -> new long[2]);
            acc[0]++;
            acc[1] += f.getFileSize();
        }
        List<Map<String, Object>> types = new ArrayList<>();
        byType.forEach((k, v) -> types.add(Http.obj("type", k, "count", v[0], "bytes", v[1])));

        LocalDate today = LocalDate.now();
        List<Map<String, Object>> daily = new ArrayList<>();
        for (int i = 13; i >= 0; i--) {
            LocalDate d = today.minusDays(i);
            long count = 0;
            long bytes = 0;
            for (FileRecord f : files) {
                if (f.getUploadedAt().toLocalDate().equals(d)) {
                    count++;
                    bytes += f.getFileSize();
                }
            }
            daily.add(Http.obj("date", d.toString(), "count", count, "bytes", bytes));
        }

        List<Map<String, Object>> recent = new ArrayList<>();
        files.stream()
                .sorted(Comparator.comparing(FileRecord::getUploadedAt).reversed())
                .limit(5)
                .forEach(f -> recent.add(Http.obj("id", f.getId(), "name", f.getOriginalFilename(),
                        "size", f.getFileSize(), "uploadedAt", f.getUploadedAt().toString())));

        return Http.obj(
                "storageUsed", fileService.storageUsed(user.getId()),
                "storageLimit", AppConfig.STORAGE_LIMIT_BYTES,
                "fileCount", files.size(),
                "folderCount", folderService.listVisible(user).size(),
                "trashCount", fileService.listTrashFiles(user).size() + fileService.listTrashFolders(user).size(),
                "sharedByMe", shares.countByOwner(user.getId()),
                "sharedWithMe", shares.countSharedWith(user.getId()),
                "byType", types,
                "dailyUploads", daily,
                "recentFiles", recent);
    }
}
