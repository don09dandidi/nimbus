package com.cloudestorage.dto;

// corpuri de cerere JSON simple (câmpuri publice, populate de Gson)
public final class Requests {
    private Requests() {}

    public static class TwoFactorLogin { public String challenge; public String code; }
    public static class Code { public String code; }
    public static class DisableTwoFactor { public String password; public String code; }
    public static class CreateFolder { public String name; public Long parentId; }
    public static class Rename { public String name; }
    public static class Move { public Long folderId; }
    public static class Share { public Long fileId; public String username; public String permission; }
    public static class CreateLink { public Integer expiresInHours; public String password; public String permission; }
    public static class Comment { public String text; }
    public static class LinkPassword { public String password; }
}
