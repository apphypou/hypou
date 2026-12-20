package app.hypou.mobile;

import android.content.Context;
import android.content.SharedPreferences;
import android.security.keystore.KeyGenParameterSpec;
import android.security.keystore.KeyProperties;
import android.util.Base64;

import com.getcapacitor.JSObject;
import com.getcapacitor.Plugin;
import com.getcapacitor.PluginCall;
import com.getcapacitor.PluginMethod;
import com.getcapacitor.annotation.CapacitorPlugin;

import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.security.KeyStore;
import java.util.regex.Pattern;
import javax.crypto.Cipher;
import javax.crypto.KeyGenerator;
import javax.crypto.SecretKey;
import javax.crypto.spec.GCMParameterSpec;

@CapacitorPlugin(name = "HypouAuthStorage")
public final class HypouAuthStorage extends Plugin {
    private static final String KEY_ALIAS = "hypou.auth.storage.v1";
    private static final Pattern AUTH_KEY = Pattern.compile("sb-[a-zA-Z0-9-]+-auth-token(?:-code-verifier|-user)?");

    @PluginMethod
    public synchronized void read(PluginCall call) {
        String name = validatedKey(call);
        if (name == null) return;
        try {
            String stored = preferences().getString(name, null);
            JSObject result = new JSObject().put("present", stored != null);
            if (stored != null && !stored.isEmpty()) {
                String[] parts = stored.split("\\.", 2);
                Cipher cipher = Cipher.getInstance("AES/GCM/NoPadding");
                cipher.init(Cipher.DECRYPT_MODE, secretKey(false), new GCMParameterSpec(128, decode(parts[0])));
                cipher.updateAAD(name.getBytes(StandardCharsets.UTF_8));
                result.put("value", new String(cipher.doFinal(decode(parts[1])), StandardCharsets.UTF_8));
            }
            call.resolve(result);
        } catch (Exception exception) {
            call.reject("Não foi possível ler a sessão.", "auth_storage_read_failed");
        }
    }

    @PluginMethod
    public synchronized void write(PluginCall call) {
        String name = validatedKey(call);
        if (name == null) return;
        String value = call.getString("value");
        try {
            String stored = "";
            if (value != null) {
                Cipher cipher = Cipher.getInstance("AES/GCM/NoPadding");
                cipher.init(Cipher.ENCRYPT_MODE, secretKey(true));
                cipher.updateAAD(name.getBytes(StandardCharsets.UTF_8));
                stored = encode(cipher.getIV()) + "." + encode(cipher.doFinal(value.getBytes(StandardCharsets.UTF_8)));
            }
            // A committed empty entry prevents resurrecting a legacy WebView session.
            if (!preferences().edit().putString(name, stored).commit()) {
                call.reject("Não foi possível gravar a sessão.", "auth_storage_write_failed");
                return;
            }
            call.resolve();
        } catch (Exception exception) {
            call.reject("Não foi possível gravar a sessão.", "auth_storage_write_failed");
        }
    }

    private SharedPreferences preferences() {
        return getContext().getSharedPreferences("hypou_auth_storage", Context.MODE_PRIVATE);
    }

    private String validatedKey(PluginCall call) {
        String name = call.getString("key");
        if (name != null && AUTH_KEY.matcher(name).matches()) return name;
        call.reject("Chave de sessão inválida.", "auth_storage_invalid_key");
        return null;
    }

    private static SecretKey secretKey(boolean create) throws Exception {
        KeyStore store = KeyStore.getInstance("AndroidKeyStore");
        store.load(null);
        SecretKey key = (SecretKey) store.getKey(KEY_ALIAS, null);
        if (key != null) return key;
        if (!create) throw new GeneralSecurityException("Session key unavailable");
        KeyGenerator generator = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, "AndroidKeyStore");
        generator.init(new KeyGenParameterSpec.Builder(KEY_ALIAS, KeyProperties.PURPOSE_ENCRYPT | KeyProperties.PURPOSE_DECRYPT)
            .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
            .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
            .build());
        return generator.generateKey();
    }

    private static String encode(byte[] value) {
        return Base64.encodeToString(value, Base64.NO_WRAP);
    }

    private static byte[] decode(String value) {
        return Base64.decode(value, Base64.NO_WRAP);
    }
}
