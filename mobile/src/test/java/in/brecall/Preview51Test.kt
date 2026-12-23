package `in`.brecall

import android.app.Application
import android.graphics.Bitmap
import android.graphics.Canvas
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.test.core.app.ApplicationProvider
import org.junit.*
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.*
import java.io.File

// Host-only design check. No service, device data or microphone.
@RunWith(RobolectricTestRunner::class)
@Config(sdk=[34],qualifiers="w360dp-h760dp-xhdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class Preview51Test {
    @get:Rule val screen=createAndroidComposeRule<Studio>()
    private fun snapshot(name:String){
        screen.mainClock.advanceTimeBy(700)
        screen.waitForIdle()
        screen.runOnIdle{
            val view=screen.activity.window.decorView
            val bmp=Bitmap.createBitmap(view.width,view.height,Bitmap.Config.ARGB_8888)
            view.draw(Canvas(bmp))
            val f=File("build/preview51/"+name+".png")
            f.parentFile!!.mkdirs()
            f.outputStream().use{bmp.compress(Bitmap.CompressFormat.PNG,100,it)}
            bmp.recycle()
        }
    }
    @Test fun render(){
        screen.waitUntil(30000){screen.onAllNodesWithText("OK").fetchSemanticsNodes().isNotEmpty()}
        screen.onNodeWithText("OK").performClick()
        val app=ApplicationProvider.getApplicationContext<Application>()
        val d=androidx.lifecycle.ViewModelProvider(screen.activity)[Desk::class.java]
        val note=Journal.start(app,"Synthetic design preview")
        try{
            val titles=listOf("Product launch","Friday design review","Studio planning","Budget and hiring","Team check-in","API walkthrough")
            screen.runOnIdle{
                d.ready=true; d.busy=false; d.theme=1
                d.history=titles.mapIndexed{i,t->StudioDb.Entry().apply{
                    id=i.toLong()+1;title=t;duration=91000L+i*57000;recorded=1797778800000L-i*11200000L
                }}
            }
            snapshot("library")
            screen.onNodeWithText("Solo").performClick()
            screen.runOnIdle{d.theme=2}
            snapshot("solo")
            screen.onNodeWithText("Auto").performClick()
            screen.runOnIdle{d.theme=1}
            val samples=listOf("Can we share the updated design tomorrow?","हाँ, मैं कल सुबह updates भेज दूँगी।","Great. Let's review the budget on Friday.")
            samples.forEachIndexed{i,v->note.line(Memory.Line(i+1,14000L*i,14000L*i+4000,1+i%2,v,.9f,.95f,false))}
            note.customTitle="Product launch";note.finalMs=0;note.duration=45000
            screen.runOnIdle{d.selected=note;d.screen="detail"}
            screen.onNodeWithText("Transcript").performClick()
            screen.waitUntil(12000){screen.onAllNodesWithText(samples.first()).fetchSemanticsNodes().isNotEmpty()}
            snapshot("note")
            val session=Session(Engine(app),0,.7f,note,null,Microphone.PHONE)
            session.stage="Listening";session.captured=45000;session.detector.meter=.34f
            screen.runOnIdle{d.theme=2;d.live=session}
            snapshot("live")
        }finally{screen.runOnIdle{d.live=null};note.remove()}
    }
}
