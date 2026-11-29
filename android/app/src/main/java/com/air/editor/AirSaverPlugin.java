package com.air.editor;

import android.Manifest;
import android.content.ContentResolver;
import android.content.ContentValues;
import android.content.Intent;
import android.media.MediaScannerConnection;
import android.net.Uri;
import android.os.Build;
import android.os.Environment;
import android.provider.MediaStore;
import android.util.Base64;

import androidx.core.content.FileProvider;

import com.getcapacitor.JSObject;
import com.getcapacitor.PermissionState;
import com.getcapacitor.Plugin;
import com.getcapacitor.PluginCall;
import com.getcapacitor.PluginMethod;
import com.getcapacitor.annotation.CapacitorPlugin;
import com.getcapacitor.annotation.Permission;
import com.getcapacitor.annotation.PermissionCallback;

import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.io.OutputStream;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

/**
 * Enregistre les fichiers produits par AIR Editor (vidéos exportées, captures PNG)
 * dans la galerie / le dossier Téléchargements du téléphone, ou les partage.
 * Le JavaScript envoie le fichier par morceaux encodés en base64 :
 *   begin({name, mime}) -> {id} ; append({id, data}) ; finish({id}) ou share({id})
 */
@CapacitorPlugin(
    name = "AirSaver",
    permissions = {
        @Permission(strings = { Manifest.permission.WRITE_EXTERNAL_STORAGE }, alias = "storage")
    }
)
public class AirSaverPlugin extends Plugin {

    private static final String FOLDER = "AIR Editor";

    private static class Pending {
        File file;
        String name;
        String mime;
    }

    private final Map<String, Pending> pending = new HashMap<>();

    @PluginMethod
    public void begin(PluginCall call) {
        String name = sanitize(call.getString("name", "export"));
        String mime = call.getString("mime", "application/octet-stream");
        try {
            File dir = new File(getContext().getCacheDir(), "air-exports");
            if (!dir.exists() && !dir.mkdirs()) throw new Exception("Dossier temporaire impossible à créer");
            String id = UUID.randomUUID().toString();
            File f = new File(dir, id + "_" + name);
            new FileOutputStream(f).close();
            Pending p = new Pending();
            p.file = f;
            p.name = name;
            p.mime = mime;
            pending.put(id, p);
            JSObject ret = new JSObject();
            ret.put("id", id);
            call.resolve(ret);
        } catch (Exception e) {
            call.reject("Préparation impossible : " + e.getMessage());
        }
    }

    @PluginMethod
    public void append(PluginCall call) {
        Pending p = pending.get(call.getString("id", ""));
        if (p == null) {
            call.reject("Fichier inconnu");
            return;
        }
        try (FileOutputStream out = new FileOutputStream(p.file, true)) {
            byte[] bytes = Base64.decode(call.getString("data", ""), Base64.DEFAULT);
            out.write(bytes);
            call.resolve();
        } catch (Exception e) {
            call.reject("Écriture impossible : " + e.getMessage());
        }
    }

    @PluginMethod
    public void finish(PluginCall call) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q && getPermissionState("storage") != PermissionState.GRANTED) {
            requestPermissionForAlias("storage", call, "storagePermsCallback");
            return;
        }
        doFinish(call);
    }

    @PermissionCallback
    private void storagePermsCallback(PluginCall call) {
        if (getPermissionState("storage") == PermissionState.GRANTED) {
            doFinish(call);
        } else {
            call.reject("Autorisation de stockage refusée");
        }
    }

    private void doFinish(PluginCall call) {
        String id = call.getString("id", "");
        Pending p = pending.remove(id);
        if (p == null) {
            call.reject("Fichier inconnu");
            return;
        }
        try {
            String location = saveToPublic(p);
            //noinspection ResultOfMethodCallIgnored
            p.file.delete();
            JSObject ret = new JSObject();
            ret.put("location", location);
            call.resolve(ret);
        } catch (Exception e) {
            call.reject("Enregistrement impossible : " + e.getMessage());
        }
    }

    @PluginMethod
    public void share(PluginCall call) {
        Pending p = pending.remove(call.getString("id", ""));
        if (p == null) {
            call.reject("Fichier inconnu");
            return;
        }
        try {
            // renomme le fichier temporaire pour que l'appli de destination voie le bon nom
            File named = new File(p.file.getParentFile(), p.name);
            if (named.exists()) //noinspection ResultOfMethodCallIgnored
                named.delete();
            File f = p.file.renameTo(named) ? named : p.file;
            Uri uri = FileProvider.getUriForFile(getContext(), getContext().getPackageName() + ".fileprovider", f);
            Intent send = new Intent(Intent.ACTION_SEND);
            send.setType(p.mime);
            send.putExtra(Intent.EXTRA_STREAM, uri);
            send.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
            Intent chooser = Intent.createChooser(send, call.getString("title", p.name));
            chooser.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
            getActivity().startActivity(chooser);
            call.resolve();
        } catch (Exception e) {
            call.reject("Partage impossible : " + e.getMessage());
        }
    }

    private String saveToPublic(Pending p) throws Exception {
        boolean video = p.mime.startsWith("video/");
        boolean image = p.mime.startsWith("image/");
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            ContentResolver cr = getContext().getContentResolver();
            Uri collection;
            String relPath;
            if (video) {
                collection = MediaStore.Video.Media.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY);
                relPath = Environment.DIRECTORY_MOVIES + "/" + FOLDER;
            } else if (image) {
                collection = MediaStore.Images.Media.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY);
                relPath = Environment.DIRECTORY_PICTURES + "/" + FOLDER;
            } else {
                collection = MediaStore.Downloads.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY);
                relPath = Environment.DIRECTORY_DOWNLOADS + "/" + FOLDER;
            }
            ContentValues values = new ContentValues();
            values.put(MediaStore.MediaColumns.DISPLAY_NAME, p.name);
            values.put(MediaStore.MediaColumns.MIME_TYPE, p.mime);
            values.put(MediaStore.MediaColumns.RELATIVE_PATH, relPath);
            values.put(MediaStore.MediaColumns.IS_PENDING, 1);
            Uri item = cr.insert(collection, values);
            if (item == null) throw new Exception("MediaStore indisponible");
            try (InputStream in = new FileInputStream(p.file); OutputStream out = cr.openOutputStream(item)) {
                if (out == null) throw new Exception("Flux de sortie indisponible");
                copy(in, out);
            } catch (Exception e) {
                cr.delete(item, null, null);
                throw e;
            }
            values.clear();
            values.put(MediaStore.MediaColumns.IS_PENDING, 0);
            cr.update(item, values, null, null);
            return relPath + "/" + p.name;
        } else {
            String type = video ? Environment.DIRECTORY_MOVIES : image ? Environment.DIRECTORY_PICTURES : Environment.DIRECTORY_DOWNLOADS;
            File dir = new File(Environment.getExternalStoragePublicDirectory(type), FOLDER);
            if (!dir.exists() && !dir.mkdirs()) throw new Exception("Dossier impossible à créer");
            File dest = new File(dir, p.name);
            try (InputStream in = new FileInputStream(p.file); OutputStream out = new FileOutputStream(dest)) {
                copy(in, out);
            }
            MediaScannerConnection.scanFile(getContext(), new String[] { dest.getAbsolutePath() }, new String[] { p.mime }, null);
            return type + "/" + FOLDER + "/" + p.name;
        }
    }

    private static void copy(InputStream in, OutputStream out) throws Exception {
        byte[] buf = new byte[1 << 16];
        int n;
        while ((n = in.read(buf)) > 0) out.write(buf, 0, n);
    }

    private static String sanitize(String name) {
        String s = name.replaceAll("[\\\\/:*?\"<>|]+", "").trim();
        return s.isEmpty() ? "export" : s;
    }
}
