package de.firetvstick2k2.nebulastream.vault.nfc
import java.io.*
import java.nio.channels.FileChannel
import java.nio.file.*
import java.security.MessageDigest
import java.util.UUID
internal interface NfcSafDocumentOperations {
 fun create(parent:String,mimeType:String,displayName:String):String
 fun openInput(document:String):InputStream
 fun openOutput(document:String):OutputStream
 fun delete(document:String):Boolean
}
internal class NfcSafContainerTransaction(private val documents:NfcSafDocumentOperations) {
 class ReplacementException(message:String,val recoveryDocument:String?=null,cause:Throwable?=null):IOException(message,cause)
 fun createOrReplace(parent:String,existing:String?,displayName:String,source:Path,password:CharArray,cacheDirectory:Path):String {
  require(displayName.isNotBlank()&&displayName!="."&&displayName!=".."&&'/' !in displayName&&'\\' !in displayName)
  require(Files.isRegularFile(source)&&Files.size(source)<=NfcFormat.MAX_CONTAINER_BYTES&&Files.isDirectory(cacheDirectory))
  // Derive the password key and authenticate the local container exactly once.
  verifyLocal(source,password)
  val token=UUID.randomUUID().toString(); val backupName=".$displayName.$token.backup"
  var backup:String?=null; var originalRemoved=false; var committed=false
  try {
   if(existing==null){
    val target=documents.create(parent,MIME,displayName)
    try { val written=copy({Files.newInputStream(source)},{documents.openOutput(target)}); verifyDocument(target,written); committed=true; return target }
    catch(f:Throwable){deleteQuietly(target);throw f}
   }
   val backupDoc=documents.create(parent,MIME,backupName); backup=backupDoc
   val originalDigest=copy({documents.openInput(existing)},{documents.openOutput(backupDoc)})
   if(!MessageDigest.isEqual(originalDigest,hash(backupDoc)))throw ReplacementException("Die Sicherung des Originals konnte nicht verifiziert werden.",backupDoc)
   val removed=try{documents.delete(existing)}catch(f:Throwable){originalRemoved=true;throw f}
   if(!removed){
    val unchanged=try{MessageDigest.isEqual(originalDigest,hash(existing))}catch(_:Throwable){false}
    originalRemoved=!unchanged
    throw ReplacementException(if(unchanged)"Das Original konnte nicht entfernt werden; es ist weiterhin unverändert." else "Der Löschstatus ist unklar. Die Sicherung bleibt erhalten.",if(originalRemoved)backupDoc else null)
   }
   originalRemoved=true
   val target=try{documents.create(parent,MIME,displayName)}catch(f:Throwable){restore(parent,backupDoc,displayName,originalDigest);originalRemoved=false;throw ReplacementException("Finalisierung fehlgeschlagen; das Original wurde wiederhergestellt.",cause=f)}
   try {
    val written=copy({Files.newInputStream(source)},{documents.openOutput(target)})
    verifyDocument(target,written)
   } catch(f:Throwable) {
    deleteQuietly(target)
    restore(parent,backupDoc,displayName,originalDigest);originalRemoved=false
    throw ReplacementException("Abschlussprüfung fehlgeschlagen; das Original wurde wiederhergestellt.",cause=f)
   }
   committed=true;deleteQuietly(backupDoc);backup=null;return target
  } catch(f:ReplacementException){throw f}
  catch(f:Throwable){
   val recovery=backup
   if(originalRemoved&&recovery!=null)try{restore(parent,recovery,displayName,hash(recovery));originalRemoved=false}catch(r:Throwable){throw ReplacementException("Wiederherstellung fehlgeschlagen. Die Sicherung muss erhalten bleiben.",recovery,r)}
   throw ReplacementException("Die NFC-Ersetzung wurde abgebrochen.",if(originalRemoved)recovery else null,f)
  } finally { if(committed||!originalRemoved)backup?.let(::deleteQuietly) }
 }
 private fun restore(parent:String,backup:String,name:String,expected:ByteArray){
  val target=documents.create(parent,MIME,name)
  try{copy({documents.openInput(backup)},{documents.openOutput(target)});if(!MessageDigest.isEqual(expected,hash(target)))throw IOException("Die wiederhergestellte Sicherung ist unvollständig.")}
  catch(f:Throwable){deleteQuietly(target);throw ReplacementException("Wiederherstellung fehlgeschlagen; die Sicherung bleibt erhalten.",backup,f)}
 }
 // Read-back is a streaming digest comparison only: AES-GCM/Argon2 authentication was already done once on the local source.
 private fun verifyDocument(doc:String,expected:ByteArray){if(!MessageDigest.isEqual(expected,hash(doc)))throw IOException("SAF-Kopie stimmt nicht mit der geprüften Quelldatei überein.")}
 private fun verifyLocal(path:Path,password:CharArray){FileChannel.open(path,StandardOpenOption.READ).use{c->NfcContainer.open(c,password).use{r->r.entries.forEach{if(!it.directory)r.extract(it.path,DISCARD)}}}}
 private fun copy(openInput:()->InputStream,openOutput:()->OutputStream):ByteArray {
  val md=MessageDigest.getInstance("SHA-256");val buffer=ByteArray(BUFFER)
  try{openInput().use{s->openOutput().use{t->while(true){val n=s.read(buffer);if(n<0)break;if(n>0){t.write(buffer,0,n);md.update(buffer,0,n)}}}};return md.digest()}
  finally{buffer.fill(0)}
 }
 private fun hash(id:String):ByteArray=documents.openInput(id).use(::digest)
 private fun digest(i:InputStream):ByteArray{val md=MessageDigest.getInstance("SHA-256");val b=ByteArray(BUFFER);try{while(true){val n=i.read(b);if(n<0)break;if(n>0)md.update(b,0,n)};return md.digest()}finally{b.fill(0)}}
 private fun deleteQuietly(id:String){try{documents.delete(id)}catch(_:Exception){}}
 private companion object{const val MIME="application/octet-stream";const val BUFFER=64*1024;val DISCARD=object:OutputStream(){override fun write(v:Int){};override fun write(b:ByteArray,o:Int,l:Int){}}}
}