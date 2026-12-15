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
  verifyLocal(source,password)
  val token=UUID.randomUUID().toString(); val pendingName=".$displayName.$token.pending"; val backupName=".$displayName.$token.backup"
  val sourceHash=hash(source); var pending:String?=null; var backup:String?=null; var committed=false; var originalRemoved=false
  try {
   val staged=documents.create(parent,MIME,pendingName); pending=staged
   copy({Files.newInputStream(source)},{documents.openOutput(staged)}); verifyDocument(staged,cacheDirectory,password,sourceHash)
   if(existing==null){val result=finalizePending(parent,staged,displayName);verifyDocument(result,cacheDirectory,password,sourceHash);committed=true;return result}
   val originalHash=hash(existing); val backupDoc=documents.create(parent,MIME,backupName);backup=backupDoc
   copy({documents.openInput(existing)},{documents.openOutput(backupDoc)})
   if(!MessageDigest.isEqual(originalHash,hash(backupDoc)))throw ReplacementException("Die Sicherung des Originals konnte nicht verifiziert werden.",backupDoc)
   val removed=try{documents.delete(existing)}catch(f:Throwable){originalRemoved=true;throw f}
   if(!removed){val unchanged=try{MessageDigest.isEqual(originalHash,hash(existing))}catch(_:Throwable){false};originalRemoved=!unchanged
    throw ReplacementException(if(unchanged)"Das Original konnte nicht entfernt werden; es ist weiterhin unverändert." else "Der Löschstatus ist unklar. Die Sicherung bleibt erhalten.",if(originalRemoved)backupDoc else null)}
   originalRemoved=true
   val result=try{finalizePending(parent,staged,displayName)}catch(f:Throwable){restore(parent,backupDoc,displayName,originalHash);originalRemoved=false;throw ReplacementException("Finalisierung fehlgeschlagen; das Original wurde wiederhergestellt.",cause=f)}
   try{verifyDocument(result,cacheDirectory,password,sourceHash)}catch(f:Throwable){deleteQuietly(result);restore(parent,backupDoc,displayName,originalHash);originalRemoved=false;throw ReplacementException("Abschlussprüfung fehlgeschlagen; das Original wurde wiederhergestellt.",cause=f)}
   committed=true;deleteQuietly(backupDoc);backup=null;return result
  }catch(f:ReplacementException){throw f}catch(f:Throwable){
   val recovery=backup
   if(originalRemoved&&recovery!=null)try{restore(parent,recovery,displayName,hash(recovery));originalRemoved=false}catch(r:Throwable){throw ReplacementException("Wiederherstellung fehlgeschlagen. Die Sicherung muss erhalten bleiben.",recovery,r)}
   throw ReplacementException("Die NFC-Ersetzung wurde abgebrochen.",if(originalRemoved)recovery else null,f)
  }finally{pending?.let(::deleteQuietly);if(committed||!originalRemoved)backup?.let(::deleteQuietly)}
 }
 private fun finalizePending(parent:String,pending:String,name:String):String{val target=documents.create(parent,MIME,name);try{copy({documents.openInput(pending)},{documents.openOutput(target)});return target}catch(f:Throwable){deleteQuietly(target);throw f}}
 private fun restore(parent:String,backup:String,name:String,expected:ByteArray){val target=documents.create(parent,MIME,name);try{copy({documents.openInput(backup)},{documents.openOutput(target)});if(!MessageDigest.isEqual(expected,hash(target)))throw IOException("Die wiederhergestellte Sicherung ist unvollständig.")}catch(f:Throwable){deleteQuietly(target);throw ReplacementException("Wiederherstellung fehlgeschlagen; die Sicherung bleibt erhalten.",backup,f)}}
 private fun verifyDocument(doc:String,cache:Path,password:CharArray,expected:ByteArray){val tmp=Files.createTempFile(cache,"nfc-saf-check-",".nfc");try{documents.openInput(doc).use{i->Files.newOutputStream(tmp,StandardOpenOption.WRITE,StandardOpenOption.TRUNCATE_EXISTING).use{i.copyTo(it,BUFFER)}};if(!MessageDigest.isEqual(expected,hash(tmp)))throw IOException("SAF-Kopie stimmt nicht mit der geprüften Quelldatei überein.");verifyLocal(tmp,password)}finally{Files.deleteIfExists(tmp)}}
 private fun verifyLocal(path:Path,password:CharArray){FileChannel.open(path,StandardOpenOption.READ).use{c->NfcContainer.open(c,password).use{r->r.entries.forEach{if(!it.directory)r.extract(it.path,DISCARD)}}}}
 private fun copy(openInput:()->InputStream,openOutput:()->OutputStream){openInput().use{s->openOutput().use{t->s.copyTo(t,BUFFER)}}}
 private fun hash(p:Path)=Files.newInputStream(p).use(::digest)
 private fun hash(id:String)=documents.openInput(id).use(::digest)
 private fun digest(i:InputStream):ByteArray{val md=MessageDigest.getInstance("SHA-256");val b=ByteArray(BUFFER);while(true){val n=i.read(b);if(n<0)break;if(n>0)md.update(b,0,n)};b.fill(0);return md.digest()}
 private fun deleteQuietly(id:String){try{documents.delete(id)}catch(_:Exception){}}
 private companion object{const val MIME="application/octet-stream";const val BUFFER=64*1024;val DISCARD=object:OutputStream(){override fun write(v:Int){};override fun write(b:ByteArray,o:Int,l:Int){}}}
}