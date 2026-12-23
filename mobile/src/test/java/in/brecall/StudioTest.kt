package `in`.brecall

import android.app.Application
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import org.junit.*
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.*

@RunWith(RobolectricTestRunner::class)
@Config(sdk=[34])
class LibraryTest {
    private val app get()=ApplicationProvider.getApplicationContext<Application>()
    @Test fun automaticLanguageReviewPreservesRawAndManualEdits(){
        val j=Journal.start(app,"Language test")
        val first="पेमेंट गेटवे इस ब्लॉक्ड बा मिसिंग की"
        val english="The payment gateway is blocked by a missing key."
        try{
            j.recognition(320,3160,1,first,false)
            j.line(Memory.Line(1,320,3160,1,first,Float.NaN,.95f,false))
            j.refineVoice(j.m.lines.first(),2)
            j.alternate(320,false,english)
            Assert.assertTrue(j.refineLanguage(j.recognized.first(),j.m.lines.first(),english,.94f))
            j.batch(1,1,Minutes.factRows(j.m,1,1),IntArray(4),false)
            j.finalMs=1;j.finish()
            val r=Journal.read(j.file)
            val row=r.m.lines.single()
            Assert.assertEquals(english,row.text)
            Assert.assertEquals(2,row.speaker)
            Assert.assertEquals(.94f,row.probability,.001f)
            Assert.assertEquals(320L,row.start)
            Assert.assertEquals(3160L,row.end)
            Assert.assertEquals(first,r.originalSpeech().single().text)
            Assert.assertEquals(first,r.raw(row).text)
            Assert.assertEquals(1,r.processed)
            Assert.assertFalse(r.refineLanguage(r.recognized.single(),row,"changed",.91f))
            r.correct(row,"Corrected by user.",2)
            val edited=Journal.read(j.file)
            Assert.assertEquals("Corrected by user.",edited.m.lines.single().text)
            Assert.assertEquals(first,edited.originalSpeech().single().text)
        }finally{j.remove()}
    }
    @Test fun reviewRejectsSplitAndOverlappingWindows(){
        val j=Journal.start(app,"Split")
        try{
            j.recognition(0,2600,1,"दो वाक्य",false)
            j.line(Memory.Line(1,0,2600,1,"दो वाक्य",.8f,.9f,false))
            j.line(Memory.Line(2,0,2600,1,"अगला",.8f,.9f,false))
            j.recognition(2600,4800,2,"एक साथ",true)
            j.line(Memory.Line(3,2600,4800,2,"एक साथ",.8f,.9f,true))
            Assert.assertFalse(j.refineLanguage(j.recognized.first(),j.m.lines.first(),"No overwrite",.95f))
            Assert.assertFalse(j.refineLanguage(j.recognized.last(),j.m.lines.last(),"No overwrite",.95f))
            Assert.assertTrue(j.originals.isEmpty())
        }finally{j.remove()}
    }
    @Test fun legacyAndProfiles(){
        val db=Room.inMemoryDatabaseBuilder(app,StudioDb::class.java).allowMainThreadQueries().build()
        val j=Journal.start(app,"Synthetic legacy")
        val raw="ठीक है, Friday को release करेंगे।"
        j.recognition(0,2400,1,raw,false)
        j.line(Memory.Line(1,0,2400,1,raw,.95f,.9f,false))
        j.rename(1,"Mina")
        j.batch(1,1,"NONE",IntArray(4),false)
        j.alternate(0,true,"Theek hai Friday ko release karenge")
        j.duration=2400;j.finalMs=0;j.finish()
        Assert.assertEquals(0,db.refresh(app.noBackupFilesDir,-1))
        Assert.assertEquals(j.created,db.notes().find("mina").single().id)
        Assert.assertEquals(1,db.notes().find("करेंगे").size)
        Assert.assertEquals(1,db.notes().find("karenge").size)
        val copy=Journal.read(j.file)
        copy.correct(copy.m.lines.first(),"We agreed to release on Wednesday.",2)
        db.index(Journal.read(j.file))
        Assert.assertEquals(1,db.notes().find("wednesday").size)
        Assert.assertEquals(raw,Journal.read(j.file).originalSpeech().first().text)
        Assert.assertTrue(j.remove())
        db.refresh(app.noBackupFilesDir,-1)
        Assert.assertTrue(db.notes().find("").isEmpty())
        val p=StudioDb.Voice();p.name="Local test";p.vector=byteArrayOf(1,2,3,4)
        db.notes().enroll(p);Assert.assertEquals(1,db.notes().voices().size)
        db.notes().forget(p.name);Assert.assertTrue(db.notes().voices().isEmpty());db.close()
    }
    @Test fun speakerProjectionSurvivesReloadAndUndo(){
        val note=Journal.start(app,"Synthetic speaker fix")
        val ids=listOf(1,0,2,2)
        val words=listOf("Hello","आज","we plan","our work")
        try{
            ids.forEachIndexed{i,id->
                val start=2000L*i
                note.recognition(start,start+1300,id,words[i],false)
                note.line(Memory.Line(i+1,start,start+1300,id,words[i],.95f,.8f,false))
            }
            note.duration=8000;note.finalMs=0;note.finish()
            note.correct(note.m.lines.last(),"our schedule",2)
            note.setSingleView(true)
            val copy=Journal.read(note.file)
            Assert.assertEquals(1,copy.voices())
            Assert.assertEquals(ids,copy.originalSpeech().map{it.speaker})
            Assert.assertEquals(words,copy.originalSpeech().map{it.text})
            val display=copy.displayed(copy.m.lines)
            Assert.assertTrue(display.all{it.speaker==1})
            Assert.assertEquals("our schedule",display.last().text)
            Assert.assertEquals(4,Transcript.turns(display,true,true).single().parts.size)
            copy.setSingleView(false)
            val restored=Journal.read(note.file)
            Assert.assertEquals(2,restored.voices())
            Assert.assertEquals(ids,restored.displayed(restored.m.lines).map{it.speaker})
            Assert.assertEquals("our schedule",restored.m.lines.last().text)
        }finally{note.remove()}
    }
    @Test fun weakVoiceMatchAndClippedQuestion(){
        val v=Voices(.70f)
        Assert.assertEquals(1,v.assign(floatArrayOf(1f,0f),1500,false).id)
        Assert.assertEquals(0,v.assign(floatArrayOf(.6f,.8f),1500,false).id)
        Assert.assertEquals(1,v.size())
        Assert.assertEquals(2,v.assign(floatArrayOf(0f,1f),1600,false).id)
        val m=Memory(java.time.LocalDate.now())
        m.lines.add(Memory.Line(1,0,1400,1,"अगले चरण के",.9f,.9f,false))
        m.lines.add(Memory.Line(2,1600,3400,1,"बैठक कब है?",.9f,.9f,false))
        m.apply(1,2,"1|QUESTION|0|-|-|-\n2|QUESTION|0|-|-|-")
        Assert.assertEquals(Memory.State.POINT,m.byLine(1)?.state)
        Assert.assertEquals(Memory.State.QUESTION,m.byLine(2)?.state)
    }
    @Test fun offlineRoomAndNotes(){
        // These are Robolectric shadows in the developer JVM. Never run this against a phone.
        val resolver=app.contentResolver
        val key=android.provider.Settings.Global.AIRPLANE_MODE_ON
        val old=android.provider.Settings.Global.getInt(resolver,key,0)
        val local=Room.inMemoryDatabaseBuilder(app,StudioDb::class.java).allowMainThreadQueries().build()
        val note=Journal.start(app,"Simulation")
        try{
            android.provider.Settings.Global.putInt(resolver,key,1)
            Assert.assertEquals(1,android.provider.Settings.Global.getInt(resolver,key,0))
            val grants=app.packageManager.getPackageInfo(app.packageName,android.content.pm.PackageManager.GET_PERMISSIONS).requestedPermissions
            Assert.assertFalse(grants.orEmpty().contains(android.Manifest.permission.INTERNET))
            val spoken=listOf("यह काम अभी बाकी है।","I'll handle the backend integration.","ठीक है, Friday को release करेंगे।")
            spoken.forEachIndexed{i,q->note.line(Memory.Line(i+1,i*3000L,i*3000L+2000L,i+1,q,.9f,.96f,false))}
            note.batch(1,3,Minutes.factRows(note.m,1,3),IntArray(4),false)
            note.finalMs=1;note.finish()
            val loaded=Journal.read(note.file)
            local.index(loaded)
            Assert.assertEquals(1,local.notes().find("friday").size)
            Assert.assertEquals(spoken,loaded.originalSpeech().map{it.text})
            Assert.assertEquals(Memory.State.CONFIRMED,loaded.m.byLine(3).state)
            Assert.assertEquals(2,loaded.m.byLine(2).ownerId)
        }finally{
            note.remove();local.close();android.provider.Settings.Global.putInt(resolver,key,old)
        }
    }
    @Test fun partialAudio(){
        val j=Journal.start(app,"Synthetic interrupted")
        val sample=ShortArray(320){it.toShort()}
        AudioFile(j.audio()).use{it.append(sample);it.append(sample)}
        RandomAccessFile(j.audio(),"rw").use{it.write(ByteArray(44))}
        Assert.assertEquals(2L,AudioFile.frames(j.audio()){it.contentEquals(sample)})
        RandomAccessFile(j.audio(),"rw").use{AudioFile.header(it)}
        Assert.assertEquals("RIFF",j.audio().readBytes().copyOfRange(0,4).decodeToString())
        Assert.assertTrue(Journal.read(j.file).finalMs<0)
        Assert.assertTrue(j.remove())
    }
}

@RunWith(RobolectricTestRunner::class)
@Config(sdk=[34],qualifiers="w360dp-h760dp")
class ComposeTest {
    @get:Rule val screen=createAndroidComposeRule<Studio>()
    @After fun releaseRoom(){
        // Robolectric replaces the Application and its SQLite handles between
        // test cases but can retain the process-wide singleton in this classloader.
        val field=StudioDb::class.java.getDeclaredField("instance").apply{isAccessible=true}
        val old=field.get(null) as? StudioDb
        field.set(null,null)
        old?.close()
    }
    @Test fun draftUpdatesAndSavedLanguageComparison(){
        screen.waitUntil(25000){screen.onAllNodesWithText("OK").fetchSemanticsNodes().isNotEmpty()}
        screen.onNodeWithText("OK").performClick()
        val app=ApplicationProvider.getApplicationContext<Application>()
        val desk=androidx.lifecycle.ViewModelProvider(screen.activity)[Desk::class.java]
        val note=Journal.start(app,"Synthetic language UI")
        // Only bind a session to Compose. No workers, recorder or service are started.
        val s=Session(Engine(app),0,.70f,note,null,Microphone.PHONE)
        try{
            s.stage="Synthetic captions"
            s.partial="The first update"
            screen.runOnIdle{desk.live=s}
            screen.mainClock.advanceTimeBy(600)
            screen.onNodeWithText("The first update").assertIsDisplayed()
            s.partial="आज मीटिंग में अपडेट देंगे"
            screen.mainClock.advanceTimeBy(300)
            screen.onNodeWithText("आज meeting में update देंगे").assertIsDisplayed()
            screen.onNodeWithText("The first update").assertDoesNotExist()
            val raw="पेमेंट गेटवे इस ब्लॉक्ड बा मिसिंग की"
            val words="The payment gateway is blocked by a missing key."
            synchronized(note.m){
                note.recognition(0,2500,1,raw,false)
                note.line(Memory.Line(1,0,2500,1,raw,Float.NaN,.91f,false))
                Assert.assertTrue(note.refineLanguage(note.recognized.first(),note.m.lines.first(),words,.94f))
            }
            s.partial=""
            screen.mainClock.advanceTimeBy(550)
            screen.onNodeWithText(words).assertIsDisplayed()
            screen.runOnIdle{desk.live=null;desk.selected=note;desk.screen="detail"}
            screen.onNodeWithText("Transcript").performClick()
            screen.waitUntil(10000){screen.onAllNodesWithText(words).fetchSemanticsNodes().size==2}
            screen.onNodeWithText(raw).assertDoesNotExist()
            screen.onNodeWithText("Exact").performClick()
            screen.waitUntil(10000){screen.onAllNodesWithText(raw).fetchSemanticsNodes().isNotEmpty()}
            screen.onNodeWithText(raw).assertIsDisplayed()
            Assert.assertNull(CaptureService.current)
        }finally{
            screen.runOnIdle{desk.live=null}
            note.remove()
        }
    }
    @Test fun oneSpeakerMixedSentence(){
        screen.waitUntil(25000){screen.onAllNodesWithText("OK").fetchSemanticsNodes().isNotEmpty()}
        screen.onNodeWithText("OK").performClick()
        val app=ApplicationProvider.getApplicationContext<Application>()
        val desk=androidx.lifecycle.ViewModelProvider(screen.activity)[Desk::class.java]
        val note=Journal.start(app,"Mixed display")
        val sentence="Good morning everyone, आज हम अपने AI application के development progress के बारे में discuss करेंगे।"
        note.customTitle="Speech test"
        try{
            val parts=listOf("Good morning everyone.","आज हम अपने आई एप्लीकेशन के डेवलपमेंट","प्रोग्रेस के बारे में डिस्कस करेंगे")
            parts.forEachIndexed{i,words->note.line(Memory.Line(i+1,i*2400L,(i+1)*2400L,1,words,.81f,.85f,false))}
            note.finalMs=1
            screen.runOnIdle{desk.selected=note;desk.screen="detail"}
            screen.onNodeWithText("Transcript").performClick()
            screen.waitUntil(10000){screen.onAllNodesWithText(sentence).fetchSemanticsNodes().isNotEmpty()}
            screen.onNodeWithText(sentence).assertIsDisplayed()
            screen.onAllNodesWithText("Speaker 1").assertCountEquals(1)
            screen.onNodeWithText(sentence).performClick()
            screen.onAllNodesWithText("Correct segment").assertCountEquals(3)
            screen.onNodeWithText("Exact").performClick()
            screen.waitUntil(10000){screen.onAllNodesWithText(parts.first()).fetchSemanticsNodes().isNotEmpty()}
            screen.onNodeWithText(sentence).assertDoesNotExist()
        }finally{note.remove()}
    }
    @Test fun soloSelectorAndExistingNoteCorrection(){
        screen.waitUntil(25000){screen.onAllNodesWithText("OK").fetchSemanticsNodes().isNotEmpty()}
        screen.onNodeWithText("OK").performClick()
        val app=ApplicationProvider.getApplicationContext<Application>()
        val desk=androidx.lifecycle.ViewModelProvider(screen.activity)[Desk::class.java]
        val note=Journal.start(app,"Solo test")
        screen.runOnIdle{desk.ready=true}
        try{
            screen.onNodeWithText("Solo").performClick()
            screen.onNodeWithText("Solo").assertIsSelected()
            screen.onNodeWithText("Auto").assertIsNotSelected()
            screen.onNodeWithText("Solo").assertHeightIsAtLeast(androidx.compose.ui.unit.Dp(48f))
            screen.onNodeWithText("Start meeting").assertDoesNotExist()
            val button=screen.onNodeWithText("Start voice note").assertIsDisplayed()
            button.assertWidthIsAtLeast(androidx.compose.ui.unit.Dp(295f))
            Assert.assertTrue(button.fetchSemanticsNode().boundsInRoot.top>
                screen.onNodeWithText("Solo").fetchSemanticsNode().boundsInRoot.bottom)
            Assert.assertNull(CaptureService.current)
            screen.onNodeWithText("Auto").performClick()
            screen.onNodeWithText("Auto").assertIsSelected()
            screen.onNodeWithText("Start meeting").assertIsDisplayed()
            screen.onNodeWithText("Start voice note").assertDoesNotExist()
            listOf(1,0,2).forEachIndexed{i,id->
                note.line(Memory.Line(i+1,i*1600L,i*1600L+1200,id,"entry "+i,.9f,.9f,false))
            }
            note.duration=4800;note.finalMs=1;note.finish()
            screen.runOnIdle{desk.selected=note;desk.screen="detail"}
            screen.onNodeWithText("Transcript").performClick()
            screen.onNodeWithText("2 speakers").performClick()
            screen.onNodeWithText("Use one speaker").performClick()
            fun finishEdit(){
                // A Room edit posts from Dispatchers.IO to the paused Android main
                // looper, outside the Compose animation clock.
                screen.waitUntil(10000){
                    org.robolectric.Shadows.shadowOf(android.os.Looper.getMainLooper()).idle()
                    !desk.busy
                }
                screen.waitForIdle()
            }
            finishEdit()
            screen.runOnIdle{
                Assert.assertEquals("Speaker edit failed", "",desk.alert)
                Assert.assertTrue("Journal did not retain the projection",Journal.read(note.file).singleView)
                Assert.assertTrue("Detail did not reload the projection",desk.selected?.singleView==true)
            }
            screen.onNodeWithText("1 speaker").assertIsDisplayed()
            screen.onNodeWithText("entry 0 entry 1 entry 2").assertIsDisplayed()
            screen.onNodeWithText("1 speaker").performClick()
            screen.onNodeWithText("Restore").performClick()
            finishEdit()
            screen.onNodeWithText("2 speakers").assertIsDisplayed()
            Assert.assertNull(CaptureService.current)
        }finally{note.remove()}
    }
    @Test fun tapAloneCannotStartMicrophone(){
        screen.waitUntil(25000){screen.onAllNodesWithText("OK").fetchSemanticsNodes().isNotEmpty()}
        screen.onNodeWithText("OK").performClick()
        val app=ApplicationProvider.getApplicationContext<Application>()
        // Permission belongs to the Robolectric shadow only, never a device.
        org.robolectric.Shadows.shadowOf(app).grantPermissions(
            android.Manifest.permission.RECORD_AUDIO,android.Manifest.permission.POST_NOTIFICATIONS)
        val desk=androidx.lifecycle.ViewModelProvider(screen.activity)[Desk::class.java]
        screen.runOnIdle{desk.ready=true;desk.solo=false}
        for(label in listOf("Start meeting","Start voice note")){
            if(label=="Start voice note")screen.onNodeWithText("Solo").performClick()
            screen.onNodeWithText(label).performClick()
            screen.onNodeWithText("Start microphone").assertIsDisplayed()
            Assert.assertNull(CaptureService.current)
            Assert.assertNull(desk.live)
            screen.onNodeWithText("Cancel").performClick()
            screen.onNodeWithText("Start microphone").assertDoesNotExist()
            Assert.assertNull(CaptureService.current)
            Assert.assertNull(desk.live)
        }
    }
    @Test fun opensWithoutRecording(){
        screen.waitUntil(25000){screen.onAllNodesWithText("OK").fetchSemanticsNodes().isNotEmpty()}
        screen.onNodeWithText("OK").performClick()
        screen.onNodeWithText("Your notes").assertIsDisplayed()
        screen.onNodeWithContentDescription("Settings").performClick()
        screen.onNodeWithText("Roman Hindi").assertIsDisplayed()
        screen.onNodeWithText("Dark").performClick()
        screen.onNodeWithText("Light").performClick()
        screen.onNodeWithContentDescription("Back").performClick()
        screen.onNodeWithText("Your notes").assertIsDisplayed()
        Assert.assertNull(CaptureService.current)
        val app=ApplicationProvider.getApplicationContext<Application>()
        val fixture=Journal.start(app,"UI test")
        AudioFile(fixture.audio()).use{it.append(ShortArray(320))}
        fixture.line(Memory.Line(1,0,2000,1,"We agreed to launch on Friday.",.99f,.94f,false))
        fixture.batch(1,1,"NONE",IntArray(4),false)
        fixture.duration=2000;fixture.finalMs=0;fixture.finish()
        val desk=androidx.lifecycle.ViewModelProvider(screen.activity)[Desk::class.java]
        screen.runOnIdle{desk.selected=fixture;desk.screen="detail"}
        screen.onNodeWithText("Transcript").performClick()
        screen.onNodeWithContentDescription("Transcribe again").assertIsDisplayed()
        screen.onNodeWithText("Exact").performClick()
        screen.onAllNodesWithText("We agreed to launch on Friday.").assertCountEquals(2)
        screen.onNodeWithContentDescription("All views").performClick()
        screen.onNodeWithText("Decisions").performClick()
        screen.onNodeWithText("Decision").assertExists()
        screen.onNodeWithContentDescription("Note options").performClick()
        screen.onNodeWithText("Export text").assertExists()
        Assert.assertTrue(fixture.remove())
    }
}
