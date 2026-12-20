package de.firetvstick2k2.nebulastream

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

private val ReaderWoodDark = Color(0xFF4A2818)
private val ReaderWood = Color(0xFF8A512C)
private val ReaderWoodLight = Color(0xFFC28A50)
private val ReaderShelfBack = Color(0xFF17110E)

@Composable
fun NebulaEbookReaderScreen(books: List<EbookLibraryItem>) {
    Column(Modifier.fillMaxSize().background(Color(0xFF05070B)).padding(horizontal=12.dp, vertical=14.dp), verticalArrangement=Arrangement.spacedBy(18.dp)) {
        Column(Modifier.fillMaxWidth().padding(top=4.dp,bottom=2.dp), horizontalAlignment=Alignment.CenterHorizontally) {
            Text("NEBULA EBOOK",color=Color(0xFF69C9FF),fontSize=12.sp,fontWeight=FontWeight.Bold,letterSpacing=2.4.sp)
            Text(androidx.compose.ui.res.stringResource(R.string.reader_bookshelf_title),color=Color.White,fontSize=25.sp,fontWeight=FontWeight.SemiBold)
        }
        Column(Modifier.fillMaxWidth().weight(1f).background(ReaderShelfBack,RoundedCornerShape(5.dp)).padding(horizontal=7.dp,vertical=8.dp)) {
            repeat(3) { shelfIndex ->
                val shelfBooks=books.drop(shelfIndex*5).take(5)
                Box(Modifier.fillMaxWidth().weight(1f).background(Brush.verticalGradient(listOf(Color(0xFF241710),Color(0xFF120D0A)))),contentAlignment=Alignment.BottomCenter) {
                    if(shelfBooks.isEmpty() && shelfIndex==1 && books.isEmpty()) {
                        Column(Modifier.align(Alignment.Center).padding(horizontal=12.dp),horizontalAlignment=Alignment.CenterHorizontally) {
                            Text(androidx.compose.ui.res.stringResource(R.string.reader_empty_title),color=Color(0xFFD8B995),fontSize=14.sp,fontWeight=FontWeight.Medium,textAlign=TextAlign.Center)
                            Spacer(Modifier.height(5.dp))
                            Text(androidx.compose.ui.res.stringResource(R.string.reader_empty_hint),color=Color(0xFF9D8A78),fontSize=11.sp,textAlign=TextAlign.Center)
                        }
                    } else Row(Modifier.fillMaxWidth().padding(horizontal=5.dp).padding(bottom=13.dp),horizontalArrangement=Arrangement.spacedBy(4.dp),verticalAlignment=Alignment.Bottom) {
                        shelfBooks.forEachIndexed { index,book ->
                            Column(Modifier.weight(1f).height((82+(index%3)*9).dp).background(Brush.horizontalGradient(listOf(Color(0xFF24445A),Color(0xFF102536),Color(0xFF31566A))),RoundedCornerShape(topStart=3.dp,topEnd=3.dp)).padding(horizontal=3.dp,vertical=5.dp),verticalArrangement=Arrangement.SpaceBetween,horizontalAlignment=Alignment.CenterHorizontally) {
                                Text(book.format,color=Color(0xFFD7C5A5),fontSize=8.sp,fontWeight=FontWeight.Bold)
                                Text(book.title,color=Color.White,fontSize=9.sp,fontWeight=FontWeight.SemiBold,maxLines=4,textAlign=TextAlign.Center)
                            }
                        }
                    }
                    Box(Modifier.align(Alignment.BottomCenter).fillMaxWidth().height(13.dp).background(Brush.verticalGradient(listOf(ReaderWoodLight,ReaderWood,ReaderWoodDark))))
                }
            }
        }
        Text(androidx.compose.ui.res.stringResource(R.string.reader_book_count,books.size),Modifier.fillMaxWidth(),color=Color(0xFF718092),fontSize=11.sp,textAlign=TextAlign.Center)
    }
}