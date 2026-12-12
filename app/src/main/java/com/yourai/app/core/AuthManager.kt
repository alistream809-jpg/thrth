package com.yourai.app.core

import android.app.Activity
import android.content.Context
import androidx.credentials.ClearCredentialStateRequest
import androidx.credentials.CredentialManager
import androidx.credentials.CustomCredential
import androidx.credentials.GetCredentialRequest
import androidx.credentials.exceptions.GetCredentialCancellationException
import androidx.credentials.exceptions.GetCredentialException
import androidx.credentials.exceptions.NoCredentialException
import com.google.android.libraries.identity.googleid.GetGoogleIdOption
import com.google.android.libraries.identity.googleid.GoogleIdTokenCredential
import com.google.firebase.FirebaseApp
import com.google.firebase.FirebaseNetworkException
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.GoogleAuthProvider
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.tasks.await

sealed interface AuthResult {
    data class Success(val email: String, val name: String, val isNew: Boolean) : AuthResult
    data class Error(val msg: String) : AuthResult
}

/** Firebase Authentication + Google ile giriş (Credential Manager). google-services.json yoksa configured=false olur. */
class AuthManager(private val ctx: Context) {
    val configured: Boolean get() = FirebaseApp.getApps(ctx).isNotEmpty()
    val email: String? get() = if (configured) FirebaseAuth.getInstance().currentUser?.email else null
    val signedIn: Boolean get() = configured && FirebaseAuth.getInstance().currentUser != null

    /** register=true: yeni hesap açma ekranı. register=false: yalnızca mevcut hesapla giriş. */
    suspend fun googleSignIn(activity: Activity, register: Boolean): AuthResult {
        if (!configured) return AuthResult.Error("Firebase henüz kurulmamış (google-services.json eksik).")
        val id = activity.resources.getIdentifier("default_web_client_id", "string", activity.packageName)
        if (id == 0) return AuthResult.Error("Google girişi hazır değil: Firebase'de Google sağlayıcısını aç, SHA-1 ekle ve google-services.json'u yeniden indir.")
        return try {
            val option = GetGoogleIdOption.Builder()
                .setFilterByAuthorizedAccounts(false).setServerClientId(activity.getString(id)).setAutoSelectEnabled(false).build()
            val res = CredentialManager.create(activity).getCredential(activity, GetCredentialRequest.Builder().addCredentialOption(option).build())
            val cred = res.credential
            if (cred !is CustomCredential || cred.type != GoogleIdTokenCredential.TYPE_GOOGLE_ID_TOKEN_CREDENTIAL)
                return AuthResult.Error("Beklenmeyen kimlik türü döndü.")
            val g = GoogleIdTokenCredential.createFrom(cred.data)
            val r = FirebaseAuth.getInstance().signInWithCredential(GoogleAuthProvider.getCredential(g.idToken, null)).await()
            val isNew = r.additionalUserInfo?.isNewUser == true
            val user = r.user
            if (!register && isNew) {
                // Giriş sekmesinde kayıtsız hesap: oluşan boş kaydı geri al.
                runCatching { user?.delete()?.await() }.onFailure { FirebaseAuth.getInstance().signOut() }
                return AuthResult.Error("Bu Google hesabıyla kayıt bulunamadı. Önce \"Kayıt ol\" sekmesini kullan.")
            }
            AuthResult.Success(user?.email.orEmpty(), user?.displayName ?: g.displayName.orEmpty(), isNew)
        } catch (e: CancellationException) { throw e
        } catch (e: GetCredentialCancellationException) { AuthResult.Error("Giriş iptal edildi.")
        } catch (e: NoCredentialException) { AuthResult.Error("Cihazda kullanılabilir Google hesabı bulunamadı. Telefona bir Google hesabı ekle.")
        } catch (e: GetCredentialException) { AuthResult.Error("Google girişi başarısız. SHA-1 ve paket adının Firebase'de doğru olduğunu kontrol et.")
        } catch (e: FirebaseNetworkException) { AuthResult.Error("Ağ bağlantısı yok.")
        } catch (e: Exception) { AuthResult.Error("Giriş başarısız: ${e.javaClass.simpleName}") }
    }

    suspend fun signOut() {
        if (configured) FirebaseAuth.getInstance().signOut()
        runCatching { CredentialManager.create(ctx).clearCredentialState(ClearCredentialStateRequest()) }
    }
}
