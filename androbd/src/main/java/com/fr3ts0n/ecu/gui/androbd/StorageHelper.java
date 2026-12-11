package com.fr3ts0n.ecu.gui.androbd;

import android.content.ContentResolver;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.UriPermission;
import android.net.Uri;
import android.provider.DocumentsContract;

import androidx.preference.PreferenceManager;

import java.io.OutputStream;
import java.util.List;
import java.util.logging.Level;
import java.util.logging.Logger;

/**
 * Helper for user-selected export/save directory via Android's native Storage Access Framework
 * (DocumentsContract + ContentResolver), without external libraries.
 */
public final class StorageHelper
{
    public static final String PREF_CUSTOM_SAVE_DIR = "custom_save_dir_uri";
    private static final Logger log = Logger.getLogger(StorageHelper.class.getName());

    public static final class CreatedDocument
    {
        public final Uri uri;
        public final OutputStream outputStream;
        public final String displayLocation;

        public CreatedDocument(Uri uri, OutputStream outputStream, String displayLocation)
        {
            this.uri = uri;
            this.outputStream = outputStream;
            this.displayLocation = displayLocation;
        }
    }

    private StorageHelper()
    {
    }

    /**
     * Persists a SAF tree URI selected via Intent.ACTION_OPEN_DOCUMENT_TREE.
     */
    public static void saveTreeUri(Context context, Uri treeUri)
    {
        if (context == null || treeUri == null) return;
        int flags = Intent.FLAG_GRANT_READ_URI_PERMISSION | Intent.FLAG_GRANT_WRITE_URI_PERMISSION;
        try
        {
            context.getContentResolver().takePersistableUriPermission(treeUri, flags);
        }
        catch (SecurityException ex)
        {
            log.log(Level.WARNING, "Could not persist full SAF permissions for " + treeUri, ex);
        }
        SharedPreferences prefs = PreferenceManager.getDefaultSharedPreferences(context);
        prefs.edit().putString(PREF_CUSTOM_SAVE_DIR, treeUri.toString()).apply();
    }

    /**
     * Clears the custom save folder preference so the app reverts to its default directory.
     */
    public static void clearTreeUri(Context context)
    {
        if (context == null) return;
        SharedPreferences prefs = PreferenceManager.getDefaultSharedPreferences(context);
        String existing = prefs.getString(PREF_CUSTOM_SAVE_DIR, null);
        if (existing != null)
        {
            try
            {
                Uri uri = Uri.parse(existing);
                int flags = Intent.FLAG_GRANT_READ_URI_PERMISSION | Intent.FLAG_GRANT_WRITE_URI_PERMISSION;
                context.getContentResolver().releasePersistableUriPermission(uri, flags);
            }
            catch (Exception ignored)
            {
                // Permission may already be revoked
            }
        }
        prefs.edit().remove(PREF_CUSTOM_SAVE_DIR).apply();
    }

    /**
     * Returns the saved SAF tree URI if configured and write permission is still persisted, else null.
     */
    public static Uri getSavedTreeUri(Context context)
    {
        if (context == null) return null;
        SharedPreferences prefs = PreferenceManager.getDefaultSharedPreferences(context);
        String raw = prefs.getString(PREF_CUSTOM_SAVE_DIR, null);
        if (raw == null || raw.trim().isEmpty())
        {
            return null;
        }
        try
        {
            Uri treeUri = Uri.parse(raw);
            if (!hasPersistedWritePermission(context, treeUri))
            {
                return null;
            }
            return treeUri;
        }
        catch (Exception ex)
        {
            log.log(Level.WARNING, "Invalid saved SAF tree URI: " + raw, ex);
            return null;
        }
    }

    public static boolean hasPersistedWritePermission(Context context, Uri treeUri)
    {
        if (context == null || treeUri == null) return false;
        List<UriPermission> perms = context.getContentResolver().getPersistedUriPermissions();
        for (UriPermission perm : perms)
        {
            if (treeUri.equals(perm.getUri()) && perm.isWritePermission())
            {
                return true;
            }
        }
        return false;
    }

    /**
     * Formats a SAF tree URI into a readable folder path for Settings UI.
     */
    public static String getDisplayPath(Context context, Uri treeUri)
    {
        if (treeUri == null)
        {
            return context.getString(R.string.custom_save_dir_default);
        }
        try
        {
            String docId = DocumentsContract.getTreeDocumentId(treeUri);
            if (docId != null && !docId.isEmpty())
            {
                if (docId.startsWith("primary:"))
                {
                    String rel = docId.substring("primary:".length());
                    return rel.isEmpty() ? "/" : rel;
                }
                return docId.replace(':', '/');
            }
        }
        catch (Exception ignored)
        {
            // fall through
        }
        String last = treeUri.getLastPathSegment();
        return (last != null && !last.isEmpty()) ? last : treeUri.toString();
    }

    /**
     * Creates a new document in the user's configured SAF folder and opens its OutputStream.
     * Returns null if no custom folder is configured or if creating/opening fails (callers should
     * fall back to the default app directory).
     */
    public static CreatedDocument createFileInSavedDir(
            Context context,
            String mimeType,
            String displayName)
    {
        Uri treeUri = getSavedTreeUri(context);
        if (treeUri == null)
        {
            return null;
        }
        try
        {
            ContentResolver resolver = context.getContentResolver();
            String treeDocId = DocumentsContract.getTreeDocumentId(treeUri);
            Uri parentDocUri = DocumentsContract.buildDocumentUriUsingTree(treeUri, treeDocId);
            Uri createdUri = DocumentsContract.createDocument(resolver, parentDocUri, mimeType, displayName);
            if (createdUri == null)
            {
                return null;
            }
            OutputStream os = resolver.openOutputStream(createdUri, "w");
            if (os == null)
            {
                return null;
            }
            String location = getDisplayPath(context, treeUri) + "/" + displayName;
            return new CreatedDocument(createdUri, os, location);
        }
        catch (Exception ex)
        {
            log.log(Level.WARNING, "SAF write failed, falling back to default directory", ex);
            return null;
        }
    }
}
