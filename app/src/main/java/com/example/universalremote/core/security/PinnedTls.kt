package com.example.universalremote.core.security

import java.security.MessageDigest
import java.security.cert.X509Certificate
import javax.net.ssl.*

/** Creates a TLS factory scoped to one device; it never changes the process-wide trust manager. */
object PinnedTls {
 fun socketFactory(expectedSha256Hex:String):SSLSocketFactory {
  val base=TrustManagerFactory.getInstance(TrustManagerFactory.getDefaultAlgorithm()).apply{init(null as java.security.KeyStore?)}
  val delegate=base.trustManagers.filterIsInstance<X509TrustManager>().single()
  val expected=expectedSha256Hex.replace(":","").uppercase()
  val pinned=object:X509TrustManager {
   override fun getAcceptedIssuers()=delegate.acceptedIssuers
   override fun checkClientTrusted(chain:Array<X509Certificate>,authType:String)=delegate.checkClientTrusted(chain,authType)
   override fun checkServerTrusted(chain:Array<X509Certificate>,authType:String){val actual=sha256(chain.first());try{delegate.checkServerTrusted(chain,authType)}catch(_:java.security.cert.CertificateException){if(actual!=expected)throw SSLPeerUnverifiedException("Untrusted certificate and pin mismatch")};if(actual!=expected)throw SSLPeerUnverifiedException("Certificate pin mismatch")}
  }
  return SSLContext.getInstance("TLS").apply{init(null,arrayOf<TrustManager>(pinned),null)}.socketFactory
 }
 private fun sha256(cert:X509Certificate)=MessageDigest.getInstance("SHA-256").digest(cert.encoded).joinToString(""){"%02X".format(it)}
}
