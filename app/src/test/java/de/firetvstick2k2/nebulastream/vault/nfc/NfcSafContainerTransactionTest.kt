package de.firetvstick2k2.nebulastream.vault.nfc
import org.junit.Assert.*
import org.junit.Test
import java.io.*
import java.nio.file.*
class NfcSafContainerTransactionTest {
 @Test fun createsAndVerifiesNewDocument()=fixture{f->val id=f.tx.createOrReplace("parent",null,"private.nfc",f.source,f.password,f.cache);assertArrayEquals(f.bytes,f.provider.bytes(id));assertEquals(setOf("private.nfc"),f.provider.names())}
 @Test fun failedBackupCopyKeepsOriginalUntouched()=fixture{f->val old="original must remain".toByteArray();f.provider.seed("old","private.nfc",old);f.provider.failWrites=setOf(2);try{f.tx.createOrReplace("parent","old","private.nfc",f.source,f.password,f.cache);fail("failure expected")}catch(e:NfcSafContainerTransaction.ReplacementException){assertTrue(e.message!!.contains("abgebrochen"))};assertArrayEquals(old,f.provider.bytes("old"));assertEquals(3,f.provider.closedInputs);assertEquals(setOf("private.nfc"),f.provider.names())}
 @Test fun failedFinalCopyRestoresOriginal()=fixture{f->val old="previous document".toByteArray();f.provider.seed("old","private.nfc",old);f.provider.failWrites=setOf(3);try{f.tx.createOrReplace("parent","old","private.nfc",f.source,f.password,f.cache);fail("failure expected")}catch(e:NfcSafContainerTransaction.ReplacementException){assertTrue(e.message!!.contains("wiederhergestellt"))};assertArrayEquals(old,f.provider.bytesByName("private.nfc"));assertEquals(setOf("private.nfc"),f.provider.names())}
 @Test fun deleteRefusalLeavesOriginalAndCleansStaging()=fixture{f->val old="untouched".toByteArray();f.provider.seed("old","private.nfc",old);f.provider.refuseDelete="old";try{f.tx.createOrReplace("parent","old","private.nfc",f.source,f.password,f.cache);fail("failure expected")}catch(e:NfcSafContainerTransaction.ReplacementException){assertTrue(e.message!!.contains("weiterhin unverändert"));assertNull(e.recoveryDocument)};assertArrayEquals(old,f.provider.bytes("old"));assertEquals(setOf("private.nfc"),f.provider.names())}
 @Test fun ambiguousDeleteThatActuallyRemovesOriginalRestoresBackup()=fixture{f->val old="original survives uncertain delete".toByteArray();f.provider.seed("old","private.nfc",old);f.provider.throwAfterDelete="old";try{f.tx.createOrReplace("parent","old","private.nfc",f.source,f.password,f.cache);fail("failure expected")}catch(e:NfcSafContainerTransaction.ReplacementException){assertTrue(e.message!!.contains("abgebrochen"))};assertArrayEquals(old,f.provider.bytesByName("private.nfc"));assertEquals(setOf("private.nfc"),f.provider.names())}
 @Test fun failedRestorePreservesBackup()=fixture{f->val old="important".toByteArray();f.provider.seed("old","private.nfc",old);f.provider.failWrites=setOf(3,4);try{f.tx.createOrReplace("parent","old","private.nfc",f.source,f.password,f.cache);fail("failure expected")}catch(e:NfcSafContainerTransaction.ReplacementException){assertNotNull(e.recoveryDocument);assertArrayEquals(old,f.provider.bytes(e.recoveryDocument!!))}}
 private fun fixture(block:(Fixture)->Unit){val root=Files.createTempDirectory("nfc-saf-test");val cache=Files.createDirectory(root.resolve("cache"));val source=root.resolve("source.nfc");val pass="test password".toCharArray();try{val payload="authenticated payload".toByteArray();Files.newOutputStream(source).use{o->NfcContainer.write(o,pass,listOf(NfcContainer.SourceEntry("note.txt",false,payload.size.toLong()){ByteArrayInputStream(payload)}))};val provider=FakeDocuments();block(Fixture(provider,NfcSafContainerTransaction(provider),source,cache,pass,Files.readAllBytes(source)))}finally{pass.fill('\u0000');root.toFile().deleteRecursively()}}
 private data class Fixture(val provider:FakeDocuments,val tx:NfcSafContainerTransaction,val source:Path,val cache:Path,val password:CharArray,val bytes:ByteArray)
 private class FakeDocuments:NfcSafDocumentOperations{
  private data class Doc(val name:String,var data:ByteArray=byteArrayOf())
  private val docs=linkedMapOf<String,Doc>();private var next=0;private var writes=0;var closedInputs=0
  var failWrites:Set<Int> = emptySet();var refuseDelete:String?=null;var throwAfterDelete:String?=null
  override fun create(parent:String,mimeType:String,displayName:String):String{val id="doc-"+(++next);docs[id]=Doc(displayName);return id}
  override fun openInput(document:String):InputStream=object:ByteArrayInputStream(requireNotNull(docs[document]).data.copyOf()){override fun close(){closedInputs++;super.close()}}
  override fun openOutput(document:String):OutputStream{writes++;if(writes in failWrites)throw IOException("Injected write failure");val target=requireNotNull(docs[document]);return object:ByteArrayOutputStream(){override fun close(){super.close();target.data=toByteArray()}}}
  override fun delete(document:String):Boolean{if(document==refuseDelete)return false;val removed=docs.remove(document)!=null;if(document==throwAfterDelete){throwAfterDelete=null;throw IOException("Injected ambiguous delete failure")};return removed}
  fun seed(id:String,name:String,data:ByteArray){docs[id]=Doc(name,data.copyOf())}
  fun bytes(id:String)=requireNotNull(docs[id]).data.copyOf()
  fun bytesByName(name:String)=requireNotNull(docs.values.firstOrNull{it.name==name}).data.copyOf()
  fun names()=docs.values.map{it.name}.toSet()
 }
}