package de.firetvstick2k2.nebulastream.vault.nfc
import android.content.ContentResolver
import android.net.Uri
import android.provider.DocumentsContract
import java.io.IOException
import java.io.InputStream
import java.io.OutputStream
import java.nio.file.Path
internal object NfcSafContainerStore {
 class ReplacementException(message:String,val recoveryDocument:Uri?=null,cause:Throwable?=null):IOException(message,cause)
 fun createOrReplace(resolver:ContentResolver,parentDocumentUri:Uri,existingDocumentUri:Uri?,displayName:String,source:Path,password:CharArray,cacheDirectory:Path):Uri{
  val adapter=AndroidDocuments(resolver)
  return try{Uri.parse(NfcSafContainerTransaction(adapter).createOrReplace(parentDocumentUri.toString(),existingDocumentUri?.toString(),displayName,source,password,cacheDirectory))}
  catch(f:NfcSafContainerTransaction.ReplacementException){throw ReplacementException(f.message?:"NFC-Ersetzung fehlgeschlagen.",f.recoveryDocument?.let(Uri::parse),f.cause)}
 }
 private class AndroidDocuments(private val resolver:ContentResolver):NfcSafDocumentOperations{
  override fun create(parent:String,mimeType:String,displayName:String):String=DocumentsContract.createDocument(resolver,Uri.parse(parent),mimeType,displayName)?.toString()?:throw IOException("SAF-Dokument konnte nicht angelegt werden: "+displayName)
  override fun openInput(document:String):InputStream=resolver.openInputStream(Uri.parse(document))?:throw IOException("SAF-Lesestrom fehlt.")
  override fun openOutput(document:String):OutputStream=resolver.openOutputStream(Uri.parse(document),"w")?:throw IOException("SAF-Schreibstrom fehlt.")
  override fun delete(document:String)=DocumentsContract.deleteDocument(resolver,Uri.parse(document))
 }
}