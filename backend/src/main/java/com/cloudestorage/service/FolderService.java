package com.cloudestorage.service;

import com.cloudestorage.model.Folder;
import com.cloudestorage.model.User;
import com.cloudestorage.repository.FolderRepository;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

// ierarhia de foldere: creare, vizibilitate (un folder din coș ascunde tot ce conține) și descendenți
public class FolderService {

    private final FolderRepository folderRepository;

    public FolderService(FolderRepository folderRepository) {
        this.folderRepository = folderRepository;
    }

    public static String cleanName(String raw, String what) {
        if (raw == null) throw new InvalidInputException(what + " lipsă");
        String name = raw.replaceAll("\\p{Cntrl}", "").trim();
        if (name.isEmpty() || name.length() > 255) {
            throw new InvalidInputException(what + " trebuie să aibă între 1 și 255 de caractere");
        }
        if (name.contains("/") || name.contains("\\")) {
            throw new InvalidInputException(what + " nu poate conține / sau \\");
        }
        return name;
    }

    public Folder create(User user, String rawName, Long parentId) {
        String name = cleanName(rawName, "Numele folderului");
        if (parentId != null) {
            requireVisibleOwned(user, parentId);
        }
        return folderRepository.save(new Folder(null, user.getId(), name, parentId, LocalDateTime.now(), null));
    }

    // folder existent, al utilizatorului și nesters (nici el, nici un strămoș)
    public Folder requireVisibleOwned(User user, long folderId) {
        Folder f = folderRepository.findById(folderId);
        if (f == null || f.ownerId() != user.getId() || hiddenIds(user.getId()).contains(folderId)) {
            throw new ApiException(404, "Folder inexistent");
        }
        return f;
    }

    // folder al utilizatorului aflat direct în coș
    public Folder requireTrashedOwned(User user, long folderId) {
        Folder f = folderRepository.findById(folderId);
        if (f == null || f.ownerId() != user.getId() || f.deletedAt() == null) {
            throw new ApiException(404, "Folder inexistent în coș");
        }
        return f;
    }

    // id-urile folderelor șterse SAU aflate sub un folder șters
    public Set<Long> hiddenIds(long ownerId) {
        List<Folder> all = folderRepository.findAllByOwner(ownerId);
        Map<Long, Folder> byId = new HashMap<>();
        for (Folder f : all) byId.put(f.id(), f);

        Set<Long> hidden = new HashSet<>();
        for (Folder f : all) {
            Folder cur = f;
            int guard = 0;
            while (cur != null && guard++ < 1000) {
                if (cur.deletedAt() != null) {
                    hidden.add(f.id());
                    break;
                }
                cur = cur.parentId() == null ? null : byId.get(cur.parentId());
            }
        }
        return hidden;
    }

    public List<Folder> listVisible(User user) {
        Set<Long> hidden = hiddenIds(user.getId());
        List<Folder> out = new ArrayList<>();
        for (Folder f : folderRepository.findAllByOwner(user.getId())) {
            if (!hidden.contains(f.id())) out.add(f);
        }
        return out;
    }

    public List<Folder> listTrash(User user) {
        List<Folder> out = new ArrayList<>();
        for (Folder f : folderRepository.findAllByOwner(user.getId())) {
            if (f.deletedAt() != null) out.add(f);
        }
        return out;
    }

    // folderul + toți descendenții lui
    public Set<Long> descendantIds(long ownerId, long folderId) {
        List<Folder> all = folderRepository.findAllByOwner(ownerId);
        Set<Long> result = new HashSet<>();
        result.add(folderId);
        boolean changed = true;
        while (changed) {
            changed = false;
            for (Folder f : all) {
                if (f.parentId() != null && result.contains(f.parentId()) && result.add(f.id())) {
                    changed = true;
                }
            }
        }
        return result;
    }

    public void trash(User user, long folderId) {
        Folder f = requireVisibleOwned(user, folderId);
        folderRepository.softDelete(f.id());
    }

    public void restore(User user, long folderId) {
        Folder f = requireTrashedOwned(user, folderId);
        Long parent = f.parentId();
        if (parent != null && hiddenIds(user.getId()).contains(parent)) {
            parent = null; // părintele e încă în coș: restaurăm în rădăcină
        }
        folderRepository.restore(f.id(), parent);
    }

    public void rename(User user, long folderId, String rawName) {
        Folder f = requireVisibleOwned(user, folderId);
        folderRepository.rename(f.id(), cleanName(rawName, "Numele folderului"));
    }
}
