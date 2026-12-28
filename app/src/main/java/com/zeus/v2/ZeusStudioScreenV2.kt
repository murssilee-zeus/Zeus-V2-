package com.zeus.v2

import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.ui.draw.clip
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.*
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import kotlinx.coroutines.launch
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.setProgress
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalConfiguration
import android.graphics.BitmapFactory
import androidx.compose.foundation.Image
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale

private val ZBG=Color(0xFF03060A); private val ZSUR=Color(0xFF0A0F16); private val ZBR=Color(0xFF1C2938); private val ZGRID=Color(0xFF111B27); private val ZEDGE=Color(0xFF344356)
private val ZP=Color(0xFF9B5CFF); private val ZPK=Color(0xFFFF4FA3); private val ZG=Color(0xFF24E58A)
private val ZT=Color(0xFFF5F7FA); private val ZM=Color(0xFF8490A0)
private val ZCY=Color(0xFF20C7E8); private val ZOR=Color(0xFFFFC857)

@Composable
fun ZeusStudioScreenV2(vm:EqViewModel,punch:PunchViewModel,onToggleEngine:()->Unit,onSave:()->Unit,onExport:()->Unit,onImport:()->Unit){
 val cfg=LocalConfiguration.current
 var page by remember{mutableIntStateOf(0)}
 val context=LocalContext.current
 val zeusLogo=remember{runCatching{context.assets.open("ui_reference/render.png").use{BitmapFactory.decodeStream(it)?.asImageBitmap()}}.getOrNull()}
 var showMenu by remember{mutableStateOf(false)}
 var showSettings by remember{mutableStateOf(false)}
 var showPresetDashboard by remember{mutableStateOf(true)}
 Column(Modifier.fillMaxSize().background(ZBG).padding(horizontal=6.dp,vertical=4.dp)){
  Row(Modifier.fillMaxWidth().height(58.dp).background(ZSUR,RoundedCornerShape(7.dp)).border(1.dp,ZEDGE,RoundedCornerShape(7.dp)).padding(horizontal=2.dp),verticalAlignment=Alignment.CenterVertically){
   Text("☰",color=ZT,fontSize=22.sp,modifier=Modifier.padding(horizontal=8.dp).clickable{showMenu=true})
   Column(Modifier.weight(1f),horizontalAlignment=Alignment.CenterHorizontally){
    if(zeusLogo!=null){
     Image(bitmap=zeusLogo,contentDescription="Zeus",contentScale=ContentScale.Fit,modifier=Modifier.height(46.dp).width(118.dp))
    } else {
     Text("ZEUS",color=ZT,fontSize=15.sp,fontWeight=FontWeight.ExtraBold)
    }
    Text(if(page==0)"EQ / PUNCH" else if(page==1)"DYNAMICS" else "AUTOEQ / PRESETS",color=ZCY,fontSize=6.sp,fontWeight=FontWeight.Bold)
   }
   Row(verticalAlignment=Alignment.CenterVertically,modifier=Modifier.padding(horizontal=2.dp)){
    ModeChip("◇","HiRes",vm.hiResEnabled,ZCY){vm.hiResEnabled=true;vm.hiResEpicenterEnabled=false;vm.spatialEnabled=false}
    ModeChip("∿","Híbrido",vm.hiResEnabled&&vm.hiResEpicenterEnabled,ZP){vm.hiResEnabled=true;vm.hiResEpicenterEnabled=true;vm.spatialEnabled=false}
    ModeChip("♬","Spatial",vm.spatialEnabled,ZG){vm.spatialEnabled=true;vm.hiResEnabled=false;vm.hiResEpicenterEnabled=false}
    ModeChip("◉","Epicenter",!vm.hiResEnabled&&!vm.spatialEnabled,ZOR){vm.hiResEnabled=false;vm.spatialEnabled=false;vm.hiResEpicenterEnabled=false}
   }
   Text("⚙",color=ZT,fontSize=22.sp,modifier=Modifier.padding(horizontal=8.dp).clickable{showSettings=true})
  }
  if(cfg.screenWidthDp <= cfg.screenHeightDp){
   Row(Modifier.fillMaxWidth().padding(vertical=4.dp),horizontalArrangement=Arrangement.spacedBy(4.dp)){
    listOf("EQ / PUNCH","DYNAMICS","AUTOEQ / PRESETS").forEachIndexed{i,label->
     Text(label,color=if(page==i)Color.Black else ZM,fontSize=7.sp,fontWeight=FontWeight.Bold,textAlign=TextAlign.Center,modifier=Modifier.weight(1f).background(if(page==i)ZP else ZSUR,RoundedCornerShape(5.dp)).border(1.dp,if(page==i)ZP else ZBR,RoundedCornerShape(5.dp)).clickable{page=i}.padding(vertical=6.dp))
    }
   }
  }
  Box(Modifier.weight(1f).fillMaxWidth()){
   if(showPresetDashboard) ZeusPresetDashboard(vm,punch)
   else if(cfg.screenWidthDp > cfg.screenHeightDp) ZeusConsoleLandscape(vm,punch)
   else when(page){0->EqPage(vm,punch,{page=1});1->DynPage(vm);2->AutoEqPage(vm,punch)}
  }
  Row(Modifier.fillMaxWidth().padding(top=4.dp),verticalAlignment=Alignment.CenterVertically){
   Text(if(vm.isEngineRunning)"● ACTIVO" else "○ DETENIDO",color=if(vm.isEngineRunning)ZG else ZM,fontSize=9.sp,modifier=Modifier.weight(1f).clickable{onToggleEngine()})
   Text(if(showPresetDashboard)"ABRIR ESTUDIO" else "VOLVER A PRESETS",color=ZCY,fontSize=8.sp,fontWeight=FontWeight.Bold,modifier=Modifier.padding(end=8.dp).clickable{showPresetDashboard=!showPresetDashboard}.padding(6.dp))
   Text(if(vm.classicPunch)"PEGADA 13 ●" else "PEGADA 13 ○",color=if(vm.classicPunch)Color.Black else ZM,fontSize=9.sp,fontWeight=FontWeight.Bold,modifier=Modifier.padding(end=6.dp).background(if(vm.classicPunch)ZOR else ZSUR,RoundedCornerShape(7.dp)).border(1.dp,ZOR,RoundedCornerShape(7.dp)).clickable{vm.classicPunch=!vm.classicPunch}.padding(horizontal=8.dp,vertical=6.dp))
   Text(if(vm.ultra64Enabled)"ULTRA 64 ●" else "ULTRA 64 ○",color=if(vm.ultra64Enabled)Color.Black else ZM,fontSize=9.sp,fontWeight=FontWeight.Bold,modifier=Modifier.padding(end=8.dp).background(if(vm.ultra64Enabled)ZCY else ZSUR,RoundedCornerShape(7.dp)).border(1.dp,ZCY,RoundedCornerShape(7.dp)).clickable{vm.ultra64Enabled=!vm.ultra64Enabled}.padding(horizontal=10.dp,vertical=6.dp))
   Text("GUARDAR",color=Color.White,fontSize=9.sp,modifier=Modifier.background(Color(0xFF0E4D3A),RoundedCornerShape(7.dp)).border(1.dp,ZG,RoundedCornerShape(7.dp)).clickable{onSave()}.padding(horizontal=12.dp,vertical=6.dp))
  }
  if(showMenu){
   AlertDialog(onDismissRequest={showMenu=false},title={Text("Zeus EQ Pro18")},text={Column(verticalArrangement=Arrangement.spacedBy(8.dp)){
    Text("Navegación y estado",fontWeight=FontWeight.Bold)
    Text("Página actual: "+(page+1)+"/3",fontSize=11.sp)
    Text(if(vm.isEngineRunning)"Motor de audio: ACTIVO" else "Motor de audio: DETENIDO",fontSize=11.sp)
    Text("FFT / Spectrum: tiempo real",fontSize=11.sp)
    Text("AutoEQ: perfiles y targets integrados",fontSize=11.sp)
   }} ,confirmButton={TextButton(onClick={showMenu=false}){Text("Cerrar")}})
  }
  if(showSettings){
   AlertDialog(onDismissRequest={showSettings=false},title={Text("Configuración")},text={Column(verticalArrangement=Arrangement.spacedBy(8.dp)){
    Row(verticalAlignment=Alignment.CenterVertically){Text("Procesamiento de audio",modifier=Modifier.weight(1f));Switch(checked=vm.isEngineRunning,onCheckedChange={onToggleEngine()})}
    Text("EQ, FFT, Punch, Dynamics y Limiter mantienen sus parámetros actuales.",fontSize=10.sp,color=ZM)
    Text("Interfaz: consola horizontal / paneles deslizables",fontSize=10.sp,color=ZM)
    Text("Configuraciones: JSON compatible para exportación",fontSize=10.sp,color=ZM)
    Text("EXPORTAR JSON",color=Color.White,fontSize=9.sp,fontWeight=FontWeight.Bold,modifier=Modifier.background(ZP,RoundedCornerShape(6.dp)).clickable{showSettings=false;onExport()}.padding(8.dp))
    Text("IMPORTAR JSON",color=Color.White,fontSize=9.sp,fontWeight=FontWeight.Bold,modifier=Modifier.background(ZSUR,RoundedCornerShape(6.dp)).border(1.dp,ZP,RoundedCornerShape(6.dp)).clickable{showSettings=false;onImport()}.padding(8.dp))
    Text("IMPORTAR JSON",color=Color.White,fontSize=9.sp,fontWeight=FontWeight.Bold,modifier=Modifier.background(ZSUR,RoundedCornerShape(6.dp)).border(1.dp,ZP,RoundedCornerShape(6.dp)).clickable{showSettings=false;onImport()}.padding(8.dp))
   }},confirmButton={TextButton(onClick={showSettings=false}){Text("Cerrar")}})
  }
 }
}

@Composable
private fun ModeChip(icon:String,label:String,active:Boolean,accent:Color,onClick:()->Unit){
 Column(Modifier.padding(horizontal=2.dp).clip(RoundedCornerShape(8.dp)).background(if(active)accent.copy(alpha=.16f) else ZSUR).border(1.dp,if(active)accent else ZBR,RoundedCornerShape(8.dp)).clickable{onClick()}.padding(horizontal=7.dp,vertical=4.dp),horizontalAlignment=Alignment.CenterHorizontally){
  Text(icon,color=accent,fontSize=14.sp,fontWeight=FontWeight.Bold)
  Text(label,color=if(active)ZT else ZM,fontSize=7.sp,fontWeight=FontWeight.Bold)
 }
}
private data class DashPreset(val name:String,val desc:String,val art:String)

@Composable
private fun ZeusPresetDashboard(vm:EqViewModel,p:PunchViewModel){
 val cfg=LocalConfiguration.current
 val hi=listOf(DashPreset("HiFi Studio","Sonido puro","🎙"),DashPreset("Audiófilo","Máxima resolución","🔊"),DashPreset("Clásico","Balance natural","🎻"),DashPreset("Jazz","Suave y relajado","🎷"),DashPreset("Rock HiRes","Potencia clara","🎸"),DashPreset("Vocal","Voces cristalinas","🎤"))
 val hy=listOf(DashPreset("Balanced","Equilibrio ideal","⚖"),DashPreset("Dynamic","Más impacto","🥁"),DashPreset("Warm","Sonido cálido","🎹"),DashPreset("Punchy","Más pegada","🔊"),DashPreset("Clear","Claridad superior","〰"),DashPreset("Versatile","Todo terreno","🎧"))
 val sp=listOf(DashPreset("Wide","Gran escenario","🎆"),DashPreset("3D Surround","Imagen 3D","🌀"),DashPreset("Cinematic","Cine en casa","🎬"),DashPreset("Immersive","Total inmersión","🎼"),DashPreset("Ambient","Espacio natural","🌲"),DashPreset("Live Room","Acústica real","🎙"))
 val bass=listOf(DashPreset("Deep Bass","Subgrave total","🔊"),DashPreset("Punch","Golpe potente","✊"),DashPreset("Rumble","Vibración real","〰"),DashPreset("Bass Boost","Más graves","📊"),DashPreset("Boom","Impacto extremo","🚘"),DashPreset("Subsonic","Ultra profundo","🌊"))
 if(cfg.screenWidthDp>cfg.screenHeightDp){
  Column(Modifier.fillMaxSize().padding(4.dp),verticalArrangement=Arrangement.spacedBy(6.dp)){
   Row(Modifier.weight(1.08f).fillMaxWidth(),horizontalArrangement=Arrangement.spacedBy(6.dp)){
    DashGroup("◇","HiRes Presets","Máxima fidelidad y detalle",ZCY,hi,Modifier.weight(1f)){applyDashPreset(vm,p,0,it)}
    DashGroup("∿","Híbrido Presets","Equilibrio perfecto",ZP,hy,Modifier.weight(1f)){applyDashPreset(vm,p,1,it)}
    DashGroup("♬","Spatial Presets","Sonido envolvente y amplio",ZG,sp,Modifier.weight(1f)){applyDashPreset(vm,p,2,it)}
   }
   Row(Modifier.weight(.92f).fillMaxWidth(),horizontalArrangement=Arrangement.spacedBy(6.dp)){
    DashGroup("♨","Epicenter Bass Presets","Bajos profundos y controlados",ZOR,bass,Modifier.weight(1.05f)){applyDashPreset(vm,p,3,it)}
    PreampDash(vm,p,Modifier.weight(1.65f))
   }
  }
 }else{
  Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(4.dp),verticalArrangement=Arrangement.spacedBy(8.dp)){
   DashGroup("◇","HiRes Presets","Máxima fidelidad y detalle",ZCY,hi,Modifier.fillMaxWidth().height(265.dp)){applyDashPreset(vm,p,0,it)}
   DashGroup("∿","Híbrido Presets","Equilibrio perfecto",ZP,hy,Modifier.fillMaxWidth().height(265.dp)){applyDashPreset(vm,p,1,it)}
   DashGroup("♬","Spatial Presets","Sonido envolvente y amplio",ZG,sp,Modifier.fillMaxWidth().height(265.dp)){applyDashPreset(vm,p,2,it)}
   DashGroup("♨","Epicenter Bass Presets","Bajos profundos y controlados",ZOR,bass,Modifier.fillMaxWidth().height(265.dp)){applyDashPreset(vm,p,3,it)}
   PreampDash(vm,p,Modifier.fillMaxWidth().height(230.dp))
  }
 }
}

@Composable
private fun DashGroup(icon:String,title:String,subtitle:String,accent:Color,items:List<DashPreset>,modifier:Modifier,onPick:(Int)->Unit){
 Column(modifier.fillMaxHeight().background(Color(0xFF070D18),RoundedCornerShape(11.dp)).border(1.dp,accent,RoundedCornerShape(11.dp)).padding(5.dp),verticalArrangement=Arrangement.spacedBy(4.dp)){
  Row(verticalAlignment=Alignment.CenterVertically){
   Text(icon,color=accent,fontSize=23.sp,modifier=Modifier.padding(horizontal=4.dp))
   Column(Modifier.weight(1f)){Text(title,color=accent,fontSize=if(title.length>20)11.sp else 13.sp,fontWeight=FontWeight.ExtraBold,maxLines=1);Text(subtitle,color=ZT.copy(alpha=.75f),fontSize=8.sp,maxLines=1)}
  }
  for(r in 0..1) Row(Modifier.weight(1f).fillMaxWidth(),horizontalArrangement=Arrangement.spacedBy(4.dp)){
   for(c in 0..2){
    val i=r*3+c;val item=items[i]
    Column(Modifier.weight(1f).fillMaxHeight().clip(RoundedCornerShape(7.dp)).background(Color(0xFF050A13)).border(1.dp,accent.copy(alpha=.8f),RoundedCornerShape(7.dp)).clickable{onPick(i)}.padding(3.dp),horizontalAlignment=Alignment.CenterHorizontally,verticalArrangement=Arrangement.Center){
     Box(Modifier.weight(1f).fillMaxWidth().background(accent.copy(alpha=.10f),RoundedCornerShape(5.dp)),contentAlignment=Alignment.Center){Text(item.art,fontSize=24.sp)}
     Text(item.name,color=Color.White,fontSize=9.sp,fontWeight=FontWeight.Bold,maxLines=1,textAlign=TextAlign.Center)
     Text(item.desc,color=ZT.copy(alpha=.8f),fontSize=7.sp,maxLines=1,textAlign=TextAlign.Center)
    }
   }
  }
 }
}

@Composable
private fun WaveDash(vm:EqViewModel,p:PunchViewModel,modifier:Modifier=Modifier){
 val db by rememberUpdatedState(p.meterMasterRmsDbfs)
 val engineOn by rememberUpdatedState(vm.isEngineRunning)
 var amp by remember{mutableFloatStateOf(0f)}
 var phase by remember{mutableFloatStateOf(0f)}
 // Sigue el nivel general de la musica: sube rapido con cada golpe y baja suave.
 LaunchedEffect(Unit){
  var last=0L
  var average=0f
  while(true){
   withFrameNanos{now->
    val dt=if(last==0L) .016f else ((now-last)/1_000_000_000f).coerceIn(0f,.05f)
    last=now
    val level=if(engineOn)((db+45f)/39f).coerceIn(0f,1f) else 0f
    average+=(level-average)*(dt*1.5f).coerceAtMost(1f)
    val target=(level*.45f+(level-average).coerceAtLeast(0f)*3f).coerceIn(0f,1f)
    val speed=if(target>amp) 25f else 7f
    amp+=(target-amp)*(dt*speed).coerceAtMost(1f)
    phase=(phase+dt*(3f+amp*9f))%(2f*Math.PI.toFloat()*100f)
   }
  }
 }
 // La eleccion de animacion y la pantalla completa sobreviven al girar el telefono.
 var style by rememberSaveable{mutableIntStateOf(0)}
 var full by rememberSaveable{mutableStateOf(false)}
 Box(modifier.clip(RoundedCornerShape(10.dp)).background(Color(0xFF02040C))){
  if(!full){ if(style<2) if(style<2) Canvas(Modifier.fillMaxSize().clipToBounds()){ if(style==0) ringTunnel(phase,amp) else colorFan(phase,amp) } else ZeusMediaVisual(style,{amp},Modifier.fillMaxSize()) else ZeusMediaVisual(style,{amp},Modifier.fillMaxSize()) }
  Row(Modifier.align(Alignment.TopEnd).padding(4.dp),horizontalArrangement=Arrangement.spacedBy(6.dp)){
   AnimButton("⇄"){style=(style+1)%8}
   AnimButton("⛶"){full=true}
  }
 }
 if(full) Dialog(onDismissRequest={full=false},properties=DialogProperties(usePlatformDefaultWidth=false)){
  Box(Modifier.fillMaxSize().background(Color.Black)){
   if(style<2) Canvas(Modifier.fillMaxSize().clipToBounds()){ if(style==0) ringTunnel(phase,amp) else colorFan(phase,amp) } else ZeusMediaVisual(style,{amp},Modifier.fillMaxSize())
   Row(Modifier.align(Alignment.TopEnd).padding(16.dp),horizontalArrangement=Arrangement.spacedBy(12.dp)){
    AnimButton("⇄"){style=(style+1)%8}
    AnimButton("✕"){full=false}
   }
  }
 }
}

@Composable
private fun AnimButton(icon:String,onClick:()->Unit){
 Box(Modifier.size(34.dp).clip(RoundedCornerShape(100)).background(Color.Black.copy(alpha=.6f)).clickable(onClick=onClick),contentAlignment=Alignment.Center){
  Text(icon,color=Color.White,fontSize=16.sp)
 }
}

// Tunel de anillos rosa y azul: avanza, gira y late con la musica.
private fun DrawScope.ringTunnel(phase:Float,amp:Float){
 val tau=2f*Math.PI.toFloat()
 val reach=kotlin.math.hypot(size.width,size.height)*.55f
 val flow=(phase/tau*.5f)%1f
 val spin=phase*.1f
 val rings=11
 val dots=36
 val pink=Color(0xFFFF4FD8)
 val cyan=Color(0xFF28E0FF)
 for(i in 0 until rings){
  val t=(i+flow)/rings
  val radius=reach*(.04f+t*t)*(1f+amp*.22f)
  val dot=(.8f+t*3.2f).dp.toPx()*(1f+amp*.6f)
  val alpha=((.25f+amp*.75f)*(t*3f).coerceAtMost(1f)*((1f-t)*5f).coerceAtMost(1f)).coerceIn(0f,1f)
  for(j in 0 until dots){
   val angle=j*tau/dots+spin
   val center=Offset(size.width*.5f+radius*kotlin.math.cos(angle),size.height*.5f+radius*kotlin.math.sin(angle))
   drawCircle(if(j%2==0) pink else cyan,radius=dot,center=center,alpha=alpha)
  }
 }
}

// Abanico multicolor: puntos alargados que salen del centro y cambian de color.
private fun DrawScope.colorFan(phase:Float,amp:Float){
 val tau=2f*Math.PI.toFloat()
 val reach=kotlin.math.hypot(size.width,size.height)*.55f
 val flow=(phase/tau*.5f)%1f
 val shift=phase/tau*36f
 val rays=60
 val rings=16
 for(j in 0 until rays){
  val angle=j*tau/rays
  val dx=kotlin.math.cos(angle)
  val dy=kotlin.math.sin(angle)
  val color=Color.hsv((j*720f/rays+shift)%360f,.9f,(.55f+amp*.45f).coerceIn(0f,1f))
  for(i in 0 until rings){
   val t=(i+flow+(j%2)*.5f)/(rings+.5f)
   val radius=reach*(.03f+t*t)*(1f+amp*.18f)
   val width=(.6f+t*5f).dp.toPx()*(1f+amp*.4f)
   val half=width*(.3f+amp*.5f)
   drawLine(color,Offset(center.x+dx*(radius-half),center.y+dy*(radius-half)),Offset(center.x+dx*(radius+half),center.y+dy*(radius+half)),
    strokeWidth=width,cap=StrokeCap.Round,alpha=(t*4f).coerceAtMost(1f)*((1f-t)*5f).coerceIn(0f,1f))
  }
 }
}

@Composable
private fun PreampDash(vm:EqViewModel,p:PunchViewModel,modifier:Modifier){
 Column(modifier.fillMaxHeight().background(Color(0xFF080817),RoundedCornerShape(18.dp)).border(1.dp,ZP,RoundedCornerShape(18.dp)).padding(7.dp),verticalArrangement=Arrangement.spacedBy(4.dp)){
  WaveDash(vm,p,Modifier.fillMaxWidth().weight(1f))
  Row(horizontalArrangement=Arrangement.spacedBy(4.dp)){
   Box(Modifier.weight(1f)){DashStatus("∿","Modo actual",when{vm.spatialEnabled->"Spatial";vm.hiResEnabled&&vm.hiResEpicenterEnabled->"Híbrido";vm.hiResEnabled->"HiRes";else->"Epicenter Bass"},ZCY)}
   Box(Modifier.weight(1f)){DashStatus("⏻","Estado",if(vm.isEngineRunning)"Activo" else "En espera",if(vm.isEngineRunning) ZG else ZM)}
  }
 }
}

@Composable
private fun DashStatus(icon:String,label:String,value:String,accent:Color){
 Row(Modifier.fillMaxWidth().background(Color(0xFF090D1A),RoundedCornerShape(8.dp)).border(1.dp,accent.copy(alpha=.35f),RoundedCornerShape(8.dp)).padding(7.dp),verticalAlignment=Alignment.CenterVertically){
  Text(icon,color=accent,fontSize=21.sp);Column(Modifier.padding(start=7.dp)){Text(label,color=ZM,fontSize=8.sp);Text(value,color=accent,fontSize=12.sp,fontWeight=FontWeight.Bold)}
 }
}
@Composable
private fun ZeusConsoleLandscape(vm:EqViewModel,punch:PunchViewModel){
    val screen=LocalConfiguration.current.screenWidthDp.dp
    val pageWidth=(screen-18.dp).coerceAtLeast(520.dp)
    val scroll=rememberScrollState()
    Row(Modifier.fillMaxSize().background(ZBG).horizontalScroll(scroll).padding(5.dp),horizontalArrangement=Arrangement.spacedBy(8.dp)){
        Column(Modifier.width(pageWidth).fillMaxHeight().verticalScroll(rememberScrollState()),verticalArrangement=Arrangement.spacedBy(8.dp)){
            ConsolePageHeader("01","ZEUS EQ","SPECTRUM + BANDS","EQ",ZP)
            Card("PREAMP GENERAL"){
                Row(verticalAlignment=Alignment.CenterVertically){
                    Text("PREAMP",color=ZT,fontSize=9.sp,fontWeight=FontWeight.Bold,modifier=Modifier.weight(1f))
                    EditableBox("PREAMP",vm.preamp,"dB",-30f,12f,Modifier.width(104.dp)){vm.preamp=it}
                }
                Slider(value=vm.preamp.coerceIn(-30f,12f),onValueChange={vm.preamp=it},enabled=!vm.preampAuto,valueRange=-30f..12f,modifier=Modifier.fillMaxWidth().height(28.dp),colors=SliderDefaults.colors(thumbColor=ZP,activeTrackColor=ZP,inactiveTrackColor=ZGRID))
            }
            AutoGainCard(vm,punch)
            Card("SPECTRUM / EQ CURVE"){
                Text("EQ GRAPH — prueba de estabilidad",color=ZT,fontSize=10.sp,fontWeight=FontWeight.Bold)
                Text("18 Hz • 20 kHz • REAL-TIME",color=ZM,fontSize=7.sp)
                Spacer(Modifier.height(5.dp))
                EqGraph(
                    vm.bands,
                    vm.selectedBandIndex,
                    vm.spectrum,
                    vm.targetCurve,
                    {vm.selectBand(it)},
                    {i,f,g->{vm.selectBand(i);vm.updateSelectedBand(frequency=f,gain=g)}},
                    Modifier.fillMaxWidth().height(300.dp)
                )
            }
            Card("SELECTED BAND"){
                val band=vm.selectedBand()
                Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.spacedBy(5.dp)){
                    EditableBox("FREQ",band?.frequency?:125f,"Hz",1f,30000f,Modifier.weight(1f)){vm.updateSelectedBand(frequency=it)}
                    EditableBox("GAIN",band?.gain?:0f,"dB",-30f,30f,Modifier.weight(1f)){vm.updateSelectedBand(gain=it)}
                    EditableBox("Q",band?.q?:1f,"",.1f,40f,Modifier.weight(1f)){vm.updateSelectedBand(q=it)}
                }
                Spacer(Modifier.height(5.dp)); Filters(vm)
            }
            Bands(vm)
            // Controles de graves recuperados en la página principal.
            // Se reutilizan los componentes ya existentes para no tocar el motor.
            SubSismoCard(vm,punch)
            PunchCard(punch,vm)
            EpicenterCard(punch)
            SplMeterCard(punch)
        }
        Column(Modifier.width(pageWidth).fillMaxHeight().verticalScroll(rememberScrollState()),verticalArrangement=Arrangement.spacedBy(8.dp)){
            ConsolePageHeader("02","DYNAMICS","CROSSOVER + COMPRESSOR","PROCESSING",ZCY)
            Card("CROSSOVER 1 — 4"){
                Text("Toca una frecuencia para editarla.",color=ZM,fontSize=9.sp); Spacer(Modifier.height(5.dp))
                Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.spacedBy(5.dp)){
                    val ranges=listOf(20f..1000f,100f..5000f,1000f..19500f,8000f..20000f)
                    ranges.forEachIndexed { idx, range ->
                        val value=vm.crossoverFrequencies.getOrElse(idx){range.start}
                        Column(Modifier.weight(1f)){
                            Text("CROSS "+(idx+1),color=ZCY,fontSize=8.sp,fontWeight=FontWeight.Bold)
                            EditableBox("Hz",value,"",range.start,range.endInclusive,Modifier.fillMaxWidth()){vm.setCrossover(idx,it)}
                        }
                    }
                }
            }
            CompCard(vm)
        }
        Column(Modifier.width(pageWidth).fillMaxHeight().verticalScroll(rememberScrollState()),verticalArrangement=Arrangement.spacedBy(8.dp)){
            ConsolePageHeader("03","OUTPUT","LIMITER + SPATIAL","FINAL",ZG)
            LimCard(vm); SpatialCard(vm)
            AutoEqSafeCard(vm)
            HarmanTargetsCard(vm)
            // Mis configuraciones dentro del flujo de página 3, debajo de Harman Targets.
            SavedPresetsCard(vm,punch)
            Card("ENGINE STATUS"){
                Text(if(vm.isEngineRunning)"ZEUS ENGINE ACTIVE" else "ZEUS ENGINE READY",color=if(vm.isEngineRunning)ZG else ZM,fontSize=12.sp,fontWeight=FontWeight.Bold)
                Spacer(Modifier.height(6.dp)); Text("EQ Graph integrado en esta prueba.",color=ZM,fontSize=9.sp)
            }
            Card("CRÉDITOS"){
                Text("MurssiLee",color=ZT,fontSize=12.sp,fontWeight=FontWeight.Bold)
                Text("E-mail: zeuseqpro18@gmail.com",color=ZM,fontSize=9.sp)
            }
        }
    }
}
@Composable
private fun ConsolePageHeader(index:String,title:String,subtitle:String,tag:String,accent:Color){
    Row(Modifier.fillMaxWidth().background(Color(0xFF080D14),RoundedCornerShape(8.dp)).border(1.dp,ZEDGE,RoundedCornerShape(8.dp)).padding(horizontal=12.dp,vertical=10.dp),verticalAlignment=Alignment.CenterVertically){
        Text(index,color=accent,fontSize=11.sp,fontWeight=FontWeight.ExtraBold,modifier=Modifier.width(28.dp))
        Column(Modifier.weight(1f)){Text(title,color=ZT,fontSize=16.sp,fontWeight=FontWeight.ExtraBold);Text(subtitle,color=ZM,fontSize=8.sp,fontWeight=FontWeight.Bold)}
        Text(tag,color=accent,fontSize=8.sp,fontWeight=FontWeight.ExtraBold,modifier=Modifier.background(accent.copy(alpha=.10f),RoundedCornerShape(5.dp)).padding(horizontal=8.dp,vertical=6.dp))
    }
}
@Composable
private fun ModeTile(title:String,subtitle:String,accent:Color,active:Boolean,modifier:Modifier){
    Column(modifier.background(if(active)accent.copy(alpha=.14f) else ZSUR,RoundedCornerShape(7.dp)).border(1.dp,if(active)accent else ZBR,RoundedCornerShape(7.dp)).padding(10.dp)){
        Text(title,color=if(active)accent else ZT,fontSize=12.sp,fontWeight=FontWeight.ExtraBold);Text(subtitle,color=ZM,fontSize=7.sp,fontWeight=FontWeight.Bold);Spacer(Modifier.height(4.dp));Text(if(active)"● READY" else "○ STANDBY",color=if(active)accent else ZM,fontSize=7.sp,fontWeight=FontWeight.Bold)
    }
}

@Composable private fun EqPage(vm:EqViewModel,punch:PunchViewModel,onGoDynamics:()->Unit){
 val cfg=LocalConfiguration.current
 if(cfg.screenHeightDp > cfg.screenWidthDp) { EqPagePortrait(vm,punch,onGoDynamics) } else { EqPageLandscape(vm,punch) }
}

@Composable private fun EqPageLandscape(vm:EqViewModel,punch:PunchViewModel){
 Row(Modifier.fillMaxSize(),horizontalArrangement=Arrangement.spacedBy(8.dp)){
  Column(Modifier.weight(1.55f).verticalScroll(rememberScrollState()),verticalArrangement=Arrangement.spacedBy(6.dp)){
   Row(verticalAlignment=Alignment.CenterVertically){
    Column(Modifier.weight(1f)){Text("SPECTRUM / EQ CURVE",color=ZT,fontSize=11.sp,fontWeight=FontWeight.Bold);Text("18 Hz  •  20 kHz  •  REAL-TIME",color=ZM,fontSize=7.sp)}
    Text("+ BANDA",color=Color.White,fontSize=8.sp,modifier=Modifier.background(ZP,RoundedCornerShape(5.dp)).clickable{vm.addBand()}.padding(horizontal=8.dp,vertical=5.dp))
   }
   EqGraph(vm.bands,vm.selectedBandIndex,vm.spectrum,vm.targetCurve,{vm.selectBand(it)},{i,f,g->vm.selectBand(i);vm.updateSelectedBand(frequency=f,gain=g)},Modifier.fillMaxWidth().height(390.dp))
   Filters(vm); BandEdit(vm); Presets(vm,punch); Bands(vm)
  }
  Column(Modifier.weight(.9f).verticalScroll(rememberScrollState()),verticalArrangement=Arrangement.spacedBy(7.dp)){
   SubSismoCard(vm,punch); PunchCard(punch,vm); EpicenterCard(punch)
            SplMeterCard(punch); SpatialCard(vm); Pipe(vm)
  }
 }
}

@Composable
private fun HarmanTargetsCard(vm:EqViewModel){
    var show by remember{mutableStateOf(false)}
    var loading by remember{mutableStateOf(false)}
    var targets by remember{mutableStateOf<List<TargetModel>>(emptyList())}
    var error by remember{mutableStateOf<String?>(null)}
    val ctx=LocalContext.current
    val scope=rememberCoroutineScope()
    Card("HARMAN TARGETS"){
        Row(verticalAlignment=Alignment.CenterVertically){
            Column(Modifier.weight(1f)){
                Text("Curvas Harman disponibles en los targets de Zeus",color=ZT,fontSize=9.sp,fontWeight=FontWeight.Bold)
                Text("Activo: "+vm.selectedTargetName,color=ZM,fontSize=8.sp)
            }
            Text("VER HARMAN",color=Color.White,fontSize=8.sp,fontWeight=FontWeight.Bold,modifier=Modifier.background(ZPK,RoundedCornerShape(6.dp)).clickable{
                if(!loading){show=true;error=null;loading=true;scope.launch{
                    try{targets=AutoEqRepository.targetModels(ctx).filter{it.name.contains("Harman",ignoreCase=true)};if(targets.isEmpty())error="No se encontraron targets Harman"}
                    catch(t:Throwable){error=t.message ?: "No se pudieron cargar los targets"}finally{loading=false}
                }}
            }.padding(horizontal=8.dp,vertical=6.dp))
        }
        if(error!=null) Text(error!!,color=ZPK,fontSize=8.sp)
    }
    if(show){
        AlertDialog(onDismissRequest={if(!loading)show=false},title={Text("Harman · Targets")},text={
            Column(Modifier.heightIn(max=380.dp)){
                if(loading){Text("Cargando targets Harman…",color=ZM,fontSize=9.sp,modifier=Modifier.padding(8.dp))}
                else{androidx.compose.foundation.lazy.LazyColumn(Modifier.weight(1f)){
                    items(targets){target->
                        Row(Modifier.fillMaxWidth().clickable{vm.selectTarget(ctx,target);show=false}.padding(vertical=8.dp),verticalAlignment=Alignment.CenterVertically){
                            Text(target.name,color=ZT,fontSize=9.sp,modifier=Modifier.weight(1f))
                            Text("USAR",color=ZP,fontSize=8.sp,fontWeight=FontWeight.Bold)
                        }
                    }
                }}
            }
        },confirmButton={TextButton(onClick={if(!loading)show=false}){Text(if(loading)"Cargando…" else "Cerrar")}})
    }
}

@Composable private fun SpatialCard(vm:EqViewModel){
 Card("ZEUS SPATIAL") {
  Row(verticalAlignment=Alignment.CenterVertically){
   Column(Modifier.weight(1f)){
    Text("SPATIAL ENGINE",color=ZT,fontSize=9.sp,fontWeight=FontWeight.Bold)
    Text(if(vm.spatialEnabled) "Stereo virtualizer activo" else "Procesamiento espacial apagado",color=ZM,fontSize=8.sp)
   }
   Switch(checked=vm.spatialEnabled,onCheckedChange={enabled->vm.spatialEnabled=enabled;if(enabled)vm.hiResEnabled=false})
  }
  S("WIDTH",vm.spatialWidth,0f..100f," %"){vm.spatialWidth=it}
  Text("Centro estable · expansión estéreo controlada",color=ZM,fontSize=8.sp)
 }
}

@Composable private fun DynPage(vm:EqViewModel){
 val cfg=LocalConfiguration.current
 if(cfg.screenHeightDp > cfg.screenWidthDp){
  Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()),verticalArrangement=Arrangement.spacedBy(7.dp)){CompCard(vm);LimCard(vm)}
 } else { DynPageLandscape(vm) }
}

@Composable private fun DynPageLandscape(vm:EqViewModel){
 Row(Modifier.fillMaxSize(),horizontalArrangement=Arrangement.spacedBy(8.dp)){
  Column(Modifier.weight(1f).verticalScroll(rememberScrollState()),verticalArrangement=Arrangement.spacedBy(7.dp)){CompCard(vm)}
  Column(Modifier.weight(1f).verticalScroll(rememberScrollState()),verticalArrangement=Arrangement.spacedBy(7.dp)){LimCard(vm)}
 }
}

@Composable private fun EqPagePortrait(vm:EqViewModel,punch:PunchViewModel,onGoDynamics:()->Unit){
 var showBandList by remember{mutableStateOf(false)}
 Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()),verticalArrangement=Arrangement.spacedBy(6.dp)){
  Card("SPECTRUM / EQ CURVE"){
   Row(verticalAlignment=Alignment.CenterVertically){
    Column(Modifier.weight(1f)){
     Text("RTA",color=ZG,fontSize=9.sp,fontWeight=FontWeight.Bold)
     Text("SPECTRUM  •  18 Hz — 20 kHz  •  REAL-TIME",color=ZT,fontSize=10.sp,fontWeight=FontWeight.SemiBold)
    }
    Text("+ BANDA",color=Color.White,fontSize=9.sp,fontWeight=FontWeight.Bold,modifier=Modifier.background(ZP,RoundedCornerShape(7.dp)).clickable{vm.addBand()}.padding(horizontal=11.dp,vertical=7.dp))
   }
   Spacer(Modifier.height(5.dp))
   Box(Modifier.fillMaxWidth().height(315.dp).clip(RoundedCornerShape(6.dp)).background(Color(0xFF05080D)).border(1.dp,ZEDGE,RoundedCornerShape(6.dp))){
    EqGraph(vm.bands,vm.selectedBandIndex,vm.spectrum,vm.targetCurve,{vm.selectBand(it)},{i,f,g->{vm.selectBand(i);vm.updateSelectedBand(frequency=f,gain=g)}},Modifier.fillMaxSize())
   }
  }

  Card("PREAMP / EQ CURVE / BANDAS"){
   Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.spacedBy(5.dp)){
    EditableBox("PREAMP",vm.preamp,"dB",-30f,12f,Modifier.weight(1f)){vm.preamp=it}
    EditableBox("FREQ",vm.selectedBand()?.frequency?:125f,"Hz",1f,30000f,Modifier.weight(1f)){vm.updateSelectedBand(frequency=it)}
    EditableBox("GAIN",vm.selectedBand()?.gain?:0f,"dB",-30f,30f,Modifier.weight(1f)){vm.updateSelectedBand(gain=it)}
    EditableBox("Q",vm.selectedBand()?.q?:1f,"",.1f,40f,Modifier.weight(1f)){vm.updateSelectedBand(q=it)}
   }
   Spacer(Modifier.height(4.dp))
   Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.spacedBy(4.dp)){
    listOf("PEAK","LOW","HIGH","LPF","HPF","BYPASS").forEachIndexed{i,t->
     Text(t,color=if((i==0 && vm.selectedBand()?.filterType==EqBand.FilterType.PEAK))Color.Black else ZT,fontSize=8.sp,textAlign=TextAlign.Center,modifier=Modifier.weight(1f).background(if(i==0)ZP else ZSUR,RoundedCornerShape(5.dp)).clickable{
      vm.updateSelectedBand(filterType=when(i){0->EqBand.FilterType.PEAK;1->EqBand.FilterType.LOW_SHELF;2->EqBand.FilterType.HIGH_SHELF;3->EqBand.FilterType.LOW_PASS;4->EqBand.FilterType.HIGH_PASS;else->EqBand.FilterType.BYPASS})
     }.padding(vertical=7.dp))
    }
   }
  }

  Bands(vm)

  Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.spacedBy(7.dp),verticalAlignment=Alignment.Top){
   Column(Modifier.weight(1f)){
    SubSismoCard(vm,punch)
   }
   Column(Modifier.weight(1.15f)){ PunchCard(punch,vm); EpicenterCard(punch)
            SplMeterCard(punch); SpatialCard(vm) }
   Column(Modifier.weight(.9f),verticalArrangement=Arrangement.spacedBy(6.dp)){ AutoGainCard(vm,punch); Card("HEADROOM") {
    if(!vm.headroomAuto) S("HEADROOM",vm.headroomTrim,-12f..6f," dB"){vm.headroomTrim=it}
    Text(if(vm.headroomAuto) "Automático según Epicenter" else "Protección de salida",color=ZM,fontSize=8.sp)
   } }
  }

  Card("MBC  →  PUNCH  →  EPICENTER  →  LIMITER"){
   Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.SpaceEvenly,verticalAlignment=Alignment.CenterVertically){
    Text("SUB/SISMO",color=ZP,fontSize=8.sp,fontWeight=FontWeight.Bold)
    Text("→",color=ZM)
    Text("MBC",color=ZT,fontSize=8.sp,fontWeight=FontWeight.Bold)
    Text("→",color=ZM)
    Text("PUNCH",color=ZT,fontSize=8.sp,fontWeight=FontWeight.Bold)
    Text("→",color=ZM)
    Text("EPICENTER",color=ZPK,fontSize=8.sp,fontWeight=FontWeight.Bold)
    Text("→",color=ZM)
    Text("LIMITER",color=ZG,fontSize=8.sp,fontWeight=FontWeight.Bold)
   }
  }

  Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.spacedBy(6.dp)){
   Text("MBC",color=ZT,fontSize=9.sp,modifier=Modifier.weight(1f).background(ZSUR,RoundedCornerShape(6.dp)).border(1.dp,ZBR,RoundedCornerShape(6.dp)).clickable{onGoDynamics()}.padding(8.dp),textAlign=TextAlign.Center)
   Text("VER BANDAS  →",color=ZT,fontSize=9.sp,modifier=Modifier.weight(1.4f).background(ZSUR,RoundedCornerShape(6.dp)).border(1.dp,ZBR,RoundedCornerShape(6.dp)) .clickable{showBandList=true}.padding(8.dp),textAlign=TextAlign.Center)
  }

  Text(if(vm.isEngineRunning)"● ACTIVO" else "○ DETENIDO",color=if(vm.isEngineRunning)ZG else ZM,fontSize=9.sp,fontWeight=FontWeight.Bold,modifier=Modifier.fillMaxWidth().padding(vertical=2.dp))
  if(showBandList){
   AlertDialog(onDismissRequest={showBandList=false},title={Text("Bandas del ecualizador")},text={
    Column(Modifier.heightIn(max=420.dp).verticalScroll(rememberScrollState()),verticalArrangement=Arrangement.spacedBy(3.dp)){
     vm.bands.forEachIndexed{i,b->
      Row(Modifier.fillMaxWidth().background(if(i==vm.selectedBandIndex)Color(0xFF1C1530) else ZSUR,RoundedCornerShape(5.dp)).clickable{vm.selectBand(i);showBandList=false}.padding(7.dp),verticalAlignment=Alignment.CenterVertically){
       Text(i.toString(),color=if(i==vm.selectedBandIndex)ZP else ZT,fontSize=9.sp,modifier=Modifier.width(28.dp))
       Text(fmt(b.frequency)+" Hz",color=ZT,fontSize=9.sp,modifier=Modifier.weight(1f))
       Text(fmt(b.gain)+" dB",color=ZPK,fontSize=9.sp)
      }
     }
    }
   },confirmButton={TextButton(onClick={showBandList=false}){Text("Cerrar")}})
  }
 }
}

@Composable private fun AutoEqPage(vm:EqViewModel, punch:PunchViewModel? = null, embedded:Boolean = false){
 val ctx=LocalContext.current
 val scope=rememberCoroutineScope()
 var query by remember{mutableStateOf("")}
 var maker by remember{mutableStateOf("")}
 var type by remember{mutableStateOf("")}
 var selected by remember{mutableStateOf<AutoEqModel?>(null)}
 var status by remember{mutableStateOf("")}
 var makerMenu by remember{mutableStateOf(false)}
 var typeMenu by remember{mutableStateOf(false)}
 val makers=remember{AutoEqRepository.manufacturers(ctx)}
 val types=remember{AutoEqRepository.types(ctx)}
 val models=remember(query,maker,type){AutoEqRepository.models(ctx,query,maker,type)}
 Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()),verticalArrangement=Arrangement.spacedBy(7.dp)){
  Card("AUTOEQ"){
   Row(verticalAlignment=Alignment.CenterVertically){
    Column(Modifier.weight(1f)){Text("☁",color=ZP,fontSize=25.sp);Text("AUTOEQ",color=ZT,fontSize=16.sp,fontWeight=FontWeight.Bold);Text("Selecciona tus audífonos y aplica su perfil",color=ZM,fontSize=9.sp)}
    Text("${AutoEqRepository.allModels(ctx).size}",color=ZP,fontSize=18.sp,fontWeight=FontWeight.Bold)
   }
   OutlinedTextField(value=query,onValueChange={query=it},singleLine=true,placeholder={Text("Buscar modelo, marca o ID...",color=ZM)},modifier=Modifier.fillMaxWidth(),leadingIcon={Text("⌕",color=ZT,fontSize=18.sp)})
   Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.spacedBy(5.dp)){
    Box(Modifier.weight(1f)){
     Text(if(maker.isBlank())"Todos los fabricantes" else maker,color=ZT,fontSize=9.sp,modifier=Modifier.fillMaxWidth().background(ZSUR,RoundedCornerShape(6.dp)).clickable{makerMenu=true}.padding(9.dp))
     DropdownMenu(expanded=makerMenu,onDismissRequest={makerMenu=false}){
      DropdownMenuItem(text={Text("Todos los fabricantes")},onClick={makerMenu=false;maker=""})
      makers.take(80).forEach{m->DropdownMenuItem(text={Text(m)},onClick={makerMenu=false;maker=m})}
     }
    }
    Box(Modifier.weight(1f)){
     Text(if(type.isBlank())"Todos los tipos" else type,color=ZT,fontSize=9.sp,modifier=Modifier.fillMaxWidth().background(ZSUR,RoundedCornerShape(6.dp)).clickable{typeMenu=true}.padding(9.dp))
     DropdownMenu(expanded=typeMenu,onDismissRequest={typeMenu=false}){
      DropdownMenuItem(text={Text("Todos los tipos")},onClick={typeMenu=false;type=""})
      types.take(40).forEach{t->DropdownMenuItem(text={Text(t)},onClick={typeMenu=false;type=t})}
     }
    }
   }
  }
  Card("TARGETS DE REFERENCIA") {
   val targets = remember { AutoEqRepository.targetModels(ctx) }
   var targetType by remember { mutableStateOf("Todos") }
   val targetTypes = remember(targets) { listOf("Todos") + targets.map { it.type }.distinct().sorted() }
   val visibleTargets = remember(targets, targetType) { if(targetType=="Todos") targets else targets.filter { it.type==targetType } }
   Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.spacedBy(4.dp),verticalAlignment=Alignment.CenterVertically) {
    Text("TARGET ACTIVO: " + vm.selectedTargetName,color=ZG,fontSize=9.sp,modifier=Modifier.weight(1f))
    Text(targetType,color=ZT,fontSize=8.sp,modifier=Modifier.background(ZSUR,RoundedCornerShape(5.dp)).clickable{targetType=if(targetType=="Todos" && targetTypes.size>1) targetTypes[1] else "Todos"}.padding(6.dp))
   }
   Column(Modifier.heightIn(max=260.dp).verticalScroll(rememberScrollState()),verticalArrangement=Arrangement.spacedBy(3.dp)) {
    visibleTargets.forEach { target ->
     Row(Modifier.fillMaxWidth().background(if(vm.selectedTargetName==target.name)Color(0xFF1C1530) else ZSUR,RoundedCornerShape(6.dp)).border(1.dp,if(vm.selectedTargetName==target.name)ZP else ZBR,RoundedCornerShape(6.dp)).clickable{vm.selectTarget(ctx,target)}.padding(7.dp),verticalAlignment=Alignment.CenterVertically) {
      Text(target.name,color=ZT,fontSize=9.sp,modifier=Modifier.weight(1f))
      Text(target.type,color=ZM,fontSize=8.sp)
      if(vm.selectedTargetName==target.name) Text("✓",color=ZG,fontSize=11.sp)
     }
    }
   }
  }
  Card("MODELOS AUTOEQ"){
   Row(verticalAlignment=Alignment.CenterVertically){
    Text("Resultados",color=ZT,fontSize=10.sp,fontWeight=FontWeight.Bold,modifier=Modifier.weight(1f))
    Text("(${models.size})",color=ZM,fontSize=9.sp)
   }
   Column(verticalArrangement=Arrangement.spacedBy(4.dp)){
    models.take(40).forEach{model->
     Row(Modifier.fillMaxWidth().background(if(selected?.path==model.path)Color(0xFF1C1530) else ZSUR,RoundedCornerShape(7.dp)).border(1.dp,if(selected?.path==model.path)ZP else ZBR,RoundedCornerShape(7.dp)).clickable{selected=model}.padding(8.dp),verticalAlignment=Alignment.CenterVertically){
      Text("◉",color=ZP,fontSize=14.sp,modifier=Modifier.padding(end=8.dp))
      Column(Modifier.weight(1f)){Text(model.name,color=ZT,fontSize=10.sp,fontWeight=FontWeight.SemiBold);Text(listOf(model.source,model.type).filter{it.isNotBlank()}.joinToString(" · ").ifBlank{"Perfil paramétrico AutoEQ"},color=ZM,fontSize=8.sp)}
      Text("APLICAR",color=Color.White,fontSize=8.sp,fontWeight=FontWeight.Bold,modifier=Modifier.background(ZP,RoundedCornerShape(5.dp)).clickable{
       selected=model
       scope.launch{status=runCatching{AutoEqRepository.load(ctx,model).also{vm.applyAutoEqProfile(it)}}.fold({"Perfil aplicado: \${model.name}"},{"Error: ${it.message ?: "Error desconocido"}"})}
      }.padding(horizontal=8.dp,vertical=6.dp))
     }
    }
    if(models.size>40) Text("Mostrando 40 de ${models.size}. Usa la búsqueda para encontrar cualquier modelo.",color=ZM,fontSize=8.sp)
   }
  }
  Card("PERFIL SELECCIONADO"){
   val m=selected
   if(m==null) Text("Selecciona un modelo de la lista.",color=ZM,fontSize=9.sp)
   else{
    Text(m.name,color=ZT,fontSize=13.sp,fontWeight=FontWeight.Bold)
    Text(listOf(m.source,m.type).filter{it.isNotBlank()}.joinToString(" · "),color=ZM,fontSize=9.sp)
    Text("APLICAR PERFIL",color=Color.White,fontSize=9.sp,fontWeight=FontWeight.Bold,modifier=Modifier.background(ZP,RoundedCornerShape(6.dp)).clickable{scope.launch{status=runCatching{AutoEqRepository.load(ctx,m).also{vm.applyAutoEqProfile(it)}}.fold({"Perfil aplicado"},{"Error: ${it.message ?: "Error desconocido"}"})}}.padding(9.dp))
   }
   if(status.isNotBlank()) Text(status,color=ZG,fontSize=9.sp)
  }
  Presets(vm,punch)
 }
}
@Composable
private fun AutoEqSafeCard(vm:EqViewModel){
 var show by remember{mutableStateOf(false)}
 var query by remember{mutableStateOf("")}
 var loading by remember{mutableStateOf(false)}
 var models by remember{mutableStateOf<List<AutoEqModel>>(emptyList())}
 var error by remember{mutableStateOf<String?>(null)}
 var selected by remember{mutableStateOf<AutoEqModel?>(null)}
 val ctx=LocalContext.current
 val scope=rememberCoroutineScope()

 Card("AUTOEQ"){
  Row(verticalAlignment=Alignment.CenterVertically){
   Column(Modifier.weight(1f)){
    Text("Corrección de auriculares basada en AutoEQ",color=ZT,fontSize=9.sp,fontWeight=FontWeight.Bold)
    Text(if(models.isEmpty())"Repositorio aislado · carga bajo demanda" else "${models.size} modelos cargados",color=ZM,fontSize=8.sp)
   }
   Text("VER MODELOS",color=Color.White,fontSize=8.sp,fontWeight=FontWeight.Bold,modifier=Modifier.background(ZP,RoundedCornerShape(6.dp)).clickable{
    if(!loading){show=true;query="";error=null;loading=true;scope.launch{
     try{models=AutoEqRepository.models(ctx);selected=null}catch(t:Throwable){error=t.message ?: "No se pudo cargar AutoEQ"}finally{loading=false}
    }}
   }.padding(horizontal=8.dp,vertical=6.dp))
  }
  if(selected!=null) Text("Seleccionado: ${selected!!.name}",color=ZP,fontSize=8.sp)
  if(error!=null) Text(error!!,color=ZPK,fontSize=8.sp)
 }
 if(show){
  AlertDialog(onDismissRequest={if(!loading)show=false},title={Text("AutoEQ · Modelos")},text={
   Column(Modifier.heightIn(max=430.dp)){
    OutlinedTextField(value=query,onValueChange={query=it},singleLine=true,label={Text("Buscar modelo")},modifier=Modifier.fillMaxWidth())
    Spacer(Modifier.height(6.dp))
    if(loading){Text("Cargando modelos…",color=ZM,fontSize=9.sp,modifier=Modifier.padding(8.dp))}else{
     val filtered=if(query.isBlank())models else models.filter{it.name.contains(query,ignoreCase=true)}
     androidx.compose.foundation.lazy.LazyColumn(Modifier.weight(1f)){
      items(filtered.take(60)){model->
       Row(Modifier.fillMaxWidth().clickable{
        if(!loading){selected=model;loading=true;error=null;scope.launch{
         try{val profile=AutoEqRepository.load(ctx,model);vm.applyAutoEqProfile(profile);show=false}
         catch(t:Throwable){error=t.message ?: "No se pudo aplicar el perfil"}
         finally{loading=false}
        }}
       }.padding(vertical=7.dp),verticalAlignment=Alignment.CenterVertically){
        Text(model.name,color=ZT,fontSize=9.sp,modifier=Modifier.weight(1f))
        Text("APLICAR",color=ZP,fontSize=8.sp)
       }
      }
     }
    }
   }
  },confirmButton={TextButton(onClick={if(!loading)show=false}){Text(if(loading)"Cargando..." else "Cerrar")}})
 }
}
@Composable private fun Card(title:String,content:@Composable ColumnScope.()->Unit){Column(Modifier.fillMaxWidth().background(ZSUR,RoundedCornerShape(7.dp)).border(1.dp,ZBR,RoundedCornerShape(7.dp)).padding(horizontal=8.dp,vertical=7.dp),verticalArrangement=Arrangement.spacedBy(5.dp)){Row(verticalAlignment=Alignment.CenterVertically){Box(Modifier.width(3.dp).height(13.dp).background(ZP,RoundedCornerShape(2.dp)));Spacer(Modifier.width(6.dp));Text(title,color=ZT,fontSize=10.sp,fontWeight=FontWeight.Bold,modifier=Modifier.weight(1f));Text("●",color=ZP.copy(alpha=.55f),fontSize=7.sp)};content()}}
@Composable private fun S(label:String,value:Float,range:ClosedFloatingPointRange<Float>,unit:String="",modifier:Modifier=Modifier.fillMaxWidth(),change:(Float)->Unit){Column(modifier){Row{Text(label,color=ZM,fontSize=9.sp,modifier=Modifier.weight(1f));var show by remember{mutableStateOf(false)}; Text(fmt(value)+unit,color=ZT,fontSize=9.sp,fontWeight=FontWeight.Bold,modifier=Modifier.clickable{show=true}.padding(4.dp)); if(show){NumberDialog(label,value,range.start,range.endInclusive,unit,{change(it);show=false},{show=false})}};Slider(value=value.coerceIn(range.start,range.endInclusive),onValueChange=change,valueRange=range,modifier=Modifier.height(26.dp),colors=SliderDefaults.colors(thumbColor=ZP,activeTrackColor=ZP,inactiveTrackColor=ZGRID))}}

@Composable private fun AutoGainCard(vm:EqViewModel,punch:PunchViewModel){
 Card("PREAMP / HEADROOM AUTO"){
  Row(verticalAlignment=Alignment.CenterVertically){
   Text("PREAMP AUTO",color=ZT,fontSize=9.sp,fontWeight=FontWeight.Bold,modifier=Modifier.weight(1f))
   Text(if(vm.preampAuto) fmt(vm.autoPreampDb())+" dB" else "MANUAL",color=ZM,fontSize=9.sp)
   Spacer(Modifier.width(6.dp))
   Switch(checked=vm.preampAuto,onCheckedChange={vm.preampAuto=it})
  }
  Row(verticalAlignment=Alignment.CenterVertically){
   Text("HEADROOM AUTO",color=ZT,fontSize=9.sp,fontWeight=FontWeight.Bold,modifier=Modifier.weight(1f))
   Text(if(vm.headroomAuto) fmt(vm.autoHeadroomDb(punch))+" dB" else "MANUAL",color=ZM,fontSize=9.sp)
   Spacer(Modifier.width(6.dp))
   Switch(checked=vm.headroomAuto,onCheckedChange={vm.headroomAuto=it})
  }
  Text("Total aplicado: "+fmt(vm.effectivePreGain(punch))+" dB",color=ZM,fontSize=8.sp)
 }
}
@Composable private fun SubSismoCard(vm:EqViewModel,p:PunchViewModel){
 Card("SUB / SISMO (18Hz - 90Hz)"){
  Row(verticalAlignment=Alignment.CenterVertically){ Text("MÓDULO",color=ZT,fontSize=9.sp,modifier=Modifier.weight(1f)); Switch(checked=p.subSismoEnabled,onCheckedChange=p::updateSubSismoEnabled) }
  Text(if(p.subSismoEnabled) "Graves profundos · frecuencia independiente" else "SUB / SISMO APAGADO",color=ZM,fontSize=9.sp)
  S("POWER",vm.subBoost,0f..12f," dB"){vm.subBoost=it}
  S("FREQ",vm.subFrequencyHz,18f..90f," Hz"){vm.subFrequencyHz=it}
  Text("SUB/SISMO → MBC → PUNCH → LIMITER",color=ZM,fontSize=8.sp)
 }
}

@Composable private fun SplMeterCard(p: PunchViewModel) {
 Card("ZEUS LEVEL METER · dBFS") {
  Text("MEDICIÓN DIGITAL DEL PCM PROCESADO · NO ES dB SPL ACÚSTICO",color=ZM,fontSize=7.sp)
  MeterBar("MASTER RMS",p.meterMasterRmsDbfs,ZCY)
  MeterBar("PEAK",p.meterPeakDbfs,ZPK)
  MeterBar("SUB / SISMI · 18–90 Hz",p.meterSubRmsDbfs,ZP)
  MeterBar("EPICENTER · SUB SINTETIZADO",p.meterEpicenterRmsDbfs,ZOR)
 }
}

@Composable private fun MeterBar(label: String, value: Float, accent: Color) {
 val level = ((value + 60f) / 60f).coerceIn(0f,1f)
 Row(Modifier.fillMaxWidth(),verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(6.dp)) {
  Text(label,color=ZM,fontSize=7.sp,fontWeight=FontWeight.Bold,modifier=Modifier.width(132.dp))
  Box(Modifier.weight(1f).height(8.dp).background(ZGRID,RoundedCornerShape(4.dp)).clip(RoundedCornerShape(4.dp))) {
   Box(Modifier.fillMaxHeight().fillMaxWidth(level).background(accent,RoundedCornerShape(4.dp)))
  }
  Text(if(value <= -119f) "−∞" else String.format(java.util.Locale.US,"%.1f",value),color=ZT,fontSize=8.sp,fontWeight=FontWeight.Bold,modifier=Modifier.width(38.dp),textAlign=TextAlign.End)
 }
}

@Composable private fun EpicenterCard(p:PunchViewModel){
 val active=p.epicenterEnabled && p.epicenterAmount>0f
 Card("EPICENTER · ZEUS BASS"){
  EpicenterSubwoofer(active=active, levelDbfs=p.meterEpicenterRmsDbfs)
  Row(Modifier.fillMaxWidth().height(IntrinsicSize.Min),horizontalArrangement=Arrangement.spacedBy(6.dp)){
   Column(Modifier.weight(1f).fillMaxHeight().background(if(p.epicenterEnabled) ZOR else Color(0xFF09121F),RoundedCornerShape(12.dp)).border(2.dp,ZOR,RoundedCornerShape(12.dp)).clickable(role=Role.Switch){p.updateEpicenterEnabled(!p.epicenterEnabled)}.padding(vertical=10.dp),horizontalAlignment=Alignment.CenterHorizontally,verticalArrangement=Arrangement.Center){
    Text("EPICENTER",color=if(p.epicenterEnabled) Color.Black else ZOR,fontSize=11.sp,fontWeight=FontWeight.ExtraBold)
    Text(if(p.epicenterEnabled) "ENCENDIDO" else "APAGADO",color=if(p.epicenterEnabled) Color.Black else ZM,fontSize=8.sp,fontWeight=FontWeight.Bold)
   }
   Row(Modifier.weight(1.5f).fillMaxHeight().background(Color(0xFF09121F),RoundedCornerShape(12.dp)).padding(3.dp),horizontalArrangement=Arrangement.spacedBy(3.dp)){
    OutputTile("ALTAVOCES","grave estéreo",!p.epicenterHeadphoneMode,Modifier.weight(1f)){p.updateEpicenterHeadphoneMode(false)}
    OutputTile("AUDÍFONOS","grave mono",p.epicenterHeadphoneMode,Modifier.weight(1f)){p.updateEpicenterHeadphoneMode(true)}
   }
  }
  Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.spacedBy(6.dp)){
   RingKnob("POWER",p.epicenterAmount,0f..12f,"",ZOR,Modifier.weight(1f)){p.updateEpicenterAmount(it)}
   RingKnob("DRIVE",p.epicenterDrive,0f..100f," %",Color(0xFFFF4D6D),Modifier.weight(1f)){p.updateEpicenterDrive(it)}
   RingKnob("DEPTH",p.epicenterDepth,0f..100f," %",Color(0xFF8B6BFF),Modifier.weight(1f)){p.updateEpicenterDepth(it)}
  }
  Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.spacedBy(6.dp)){
   TallFader("HARMONICS",p.epicenterHarmonics,0f..100f," %",Color(0xFFA6E63D),Modifier.weight(1f)){p.updateEpicenterHarmonics(it)}
   TallFader("SWEEP",p.epicenterSweepHz,30f..200f," Hz",ZCY,Modifier.weight(1f)){p.updateEpicenterSweep(it)}
   TallFader("SUBGRAVE",p.epicenterFrequencyHz,18f..150f," Hz",Color(0xFF2FE6E0),Modifier.weight(1f)){p.updateEpicenterFrequency(it)}
  }
  Text(if(!active) "OFF · módulo detenido" else "ACTIVO · 4 motores · POWER 0–12",color=if(!active) ZM else ZPK,fontSize=8.sp)
  Text("Desliza para ajustar o toca el número para escribirlo. En HI-RES usa el interruptor EPIC.",color=ZM,fontSize=8.sp)
 }
}

@Composable private fun OutputTile(label:String,detail:String,selected:Boolean,modifier:Modifier,onPick:()->Unit){
 Column(modifier.fillMaxHeight().background(if(selected) ZCY else Color.Transparent,RoundedCornerShape(10.dp)).clickable(role=Role.RadioButton,onClick=onPick).padding(vertical=10.dp),horizontalAlignment=Alignment.CenterHorizontally,verticalArrangement=Arrangement.Center){
  Text(label,color=if(selected) Color.Black else ZT,fontSize=9.sp,fontWeight=FontWeight.ExtraBold)
  Text(detail,color=if(selected) Color.Black else ZM,fontSize=7.sp)
 }
}

/** Número del control; al tocarlo se puede escribir el valor exacto. */
@Composable private fun ValueText(label:String,value:Float,range:ClosedFloatingPointRange<Float>,unit:String,change:(Float)->Unit){
 var show by remember{mutableStateOf(false)}
 Text(fmt(value)+unit,color=ZT,fontSize=10.sp,fontWeight=FontWeight.ExtraBold,modifier=Modifier.clickable{show=true}.padding(4.dp))
 if(show){NumberDialog(label,value,range.start,range.endInclusive,unit,{change(it);show=false},{show=false})}
}

/** Arrastre relativo: subir (o ir a la derecha) aumenta el valor. */
@Composable private fun Modifier.dragValue(label:String,value:Float,range:ClosedFloatingPointRange<Float>,horizontal:Boolean,change:(Float)->Unit):Modifier{
 val latest by rememberUpdatedState(value)
 val onChange by rememberUpdatedState(change)
 return this.semantics{
  contentDescription=label
  progressBarRangeInfo=ProgressBarRangeInfo(value,range)
  setProgress{v->onChange(v.coerceIn(range.start,range.endInclusive));true}
 }.pointerInput(range){
  var current=0f
  detectDragGestures(onDragStart={current=latest}){ touch,drag ->
   touch.consume()
   val pixels=-drag.y+(if(horizontal) drag.x else 0f)
   current=(current+pixels/(size.height*1.6f)*(range.endInclusive-range.start)).coerceIn(range.start,range.endInclusive)
   onChange(current)
  }
 }
}

@Composable private fun RingKnob(label:String,value:Float,range:ClosedFloatingPointRange<Float>,unit:String,accent:Color,modifier:Modifier,change:(Float)->Unit){
 val fraction=((value-range.start)/(range.endInclusive-range.start)).coerceIn(0f,1f)
 Column(modifier.background(Color(0xFF09121F),RoundedCornerShape(12.dp)).padding(vertical=8.dp),horizontalAlignment=Alignment.CenterHorizontally){
  Box(Modifier.padding(horizontal=6.dp).widthIn(max=104.dp).fillMaxWidth().aspectRatio(1f),contentAlignment=Alignment.Center){
   Canvas(Modifier.fillMaxSize().dragValue(label,value,range,true,change)){
    val width=size.minDimension*.12f
    val arc=androidx.compose.ui.geometry.Size(size.width-width,size.height-width)
    val corner=Offset(width/2,width/2)
    drawArc(Color(0xFF1A2C42),-90f,360f,false,corner,arc,style=Stroke(width))
    drawArc(accent,-90f,360f*fraction,false,corner,arc,style=Stroke(width))
   }
   ValueText(label,value,range,unit,change)
  }
  Text(label,color=accent,fontSize=8.sp,fontWeight=FontWeight.Bold)
 }
}

@Composable private fun TallFader(label:String,value:Float,range:ClosedFloatingPointRange<Float>,unit:String,accent:Color,modifier:Modifier,change:(Float)->Unit){
 val fraction=((value-range.start)/(range.endInclusive-range.start)).coerceIn(0f,1f)
 Column(modifier.background(Color(0xFF09121F),RoundedCornerShape(12.dp)).padding(vertical=8.dp),horizontalAlignment=Alignment.CenterHorizontally){
  Canvas(Modifier.fillMaxWidth().height(116.dp).dragValue(label,value,range,false,change)){
   val knobW=34.dp.toPx().coerceAtMost(size.width); val knobH=16.dp.toPx(); val track=7.dp.toPx()
   val x=size.width/2
   drawLine(Color(0xFF1A2C42),Offset(x,knobH/2),Offset(x,size.height-knobH/2),track,StrokeCap.Round)
   val y=knobH/2+(size.height-knobH)*(1f-fraction)
   drawRoundRect(accent,Offset(x-knobW/2,y-knobH/2),androidx.compose.ui.geometry.Size(knobW,knobH),androidx.compose.ui.geometry.CornerRadius(5.dp.toPx()))
  }
  ValueText(label,value,range,unit,change)
  Text(label,color=accent,fontSize=8.sp,fontWeight=FontWeight.Bold)
 }
}

@Composable private fun PunchCard(p:PunchViewModel,vm:EqViewModel){
 Card("BASS / PUNCH") {
  Text("Bass controls · Audio Framework / DynamicsProcessing",color=ZM,fontSize=9.sp)
  S("BASS AMOUNT",p.bassAmount,0f..100f," %"){p.updateBassAmount(it)}
  S("BASS FREQ",p.bassFrequencyHz,25f..120f," Hz"){p.updateBassFrequency(it)}
  Row(verticalAlignment=Alignment.CenterVertically){
   Text("BASS MONO",color=ZT,fontSize=9.sp,modifier=Modifier.weight(1f))
   Switch(checked=p.bassMono,onCheckedChange=p::updateBassMono)
  }
  S("HARMONICS",p.bassHarmonics,0f..100f," %"){p.updateBassHarmonics(it)}
  Spacer(Modifier.height(2.dp))
  Row(verticalAlignment=Alignment.CenterVertically){ Text("BASS PUNCH",color=ZP,fontSize=11.sp,fontWeight=FontWeight.Bold,modifier=Modifier.weight(1f)); Switch(checked=p.bassPunchEnabled,onCheckedChange=p::updateBassPunchEnabled) }
  S("Amount",p.amount,0f..100f," %"){p.updatePunchAmount(it)}
  S("Center",p.centerHz,35f..65f," Hz"){p.updatePunchCenter(it)}
  S("Q",p.q,.5f..3f){p.updatePunchQ(it)}
  if(!vm.headroomAuto) S("Headroom trim",vm.headroomTrim,-12f..6f," dB"){vm.headroomTrim=it}
 }
}

@Composable private fun CompCard(vm:EqViewModel){
 var b by remember{mutableIntStateOf(0)}
 val n=listOf("LOW","LO-MID","HI-MID","HIGH")
 val th=listOf(vm.compMbThLow,vm.compMbThLoMid,vm.compMbThHiMid,vm.compMbThHigh)
 val ra=listOf(vm.compMbRatioLow,vm.compMbRatioLoMid,vm.compMbRatioHiMid,vm.compMbRatioHigh)
 val knee=listOf(vm.compMbKneeLow,vm.compMbKneeLoMid,vm.compMbKneeHiMid,vm.compMbKneeHigh)
 val at=listOf(vm.compMbAttackLow,vm.compMbAttackLoMid,vm.compMbAttackHiMid,vm.compMbAttackHigh)
 val re=listOf(vm.compMbReleaseLow,vm.compMbReleaseLoMid,vm.compMbReleaseHiMid,vm.compMbReleaseHigh)
 val pre=listOf(vm.compMbPreGainLow,vm.compMbPreGainLoMid,vm.compMbPreGainHiMid,vm.compMbPreGainHigh)
 val post=listOf(vm.compMbPostGainLow,vm.compMbPostGainLoMid,vm.compMbPostGainHiMid,vm.compMbPostGainHigh)
 Card("COMPRESOR MULTIBANDA"){
  Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.spacedBy(3.dp)){n.forEachIndexed{i,x->Text(x,color=if(b==i)Color.Black else ZT,fontSize=8.sp,textAlign=TextAlign.Center,modifier=Modifier.weight(1f).background(if(b==i)ZP else Color(0xFF1A1B22),RoundedCornerShape(5.dp)).clickable{b=i}.padding(vertical=6.dp))}}
  Row(Modifier.fillMaxWidth().height(66.dp),horizontalArrangement=Arrangement.spacedBy(3.dp)){
   listOf("20Hz–120Hz","120Hz–1.2k","1.2k–8k","8k–20k").forEachIndexed{i,label->Box(Modifier.weight(1f).fillMaxHeight().background(if(i==b)ZP.copy(alpha=.22f) else ZSUR,RoundedCornerShape(5.dp)).border(1.dp,if(i==b)ZP else ZBR,RoundedCornerShape(5.dp)).clickable{b=i},contentAlignment=Alignment.Center){Text(label,color=if(i==b)ZP else ZM,fontSize=8.sp,textAlign=TextAlign.Center)}}}
  Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.spacedBy(5.dp)){
   S("PRE",pre[b],-12f..12f," dB",Modifier.weight(1f)){uPre(vm,b,it)}
   S("THRESHOLD",th[b],-60f..0f," dB",Modifier.weight(1f)){uTh(vm,b,it)}
   S("POST",post[b],-12f..12f," dB",Modifier.weight(1f)){uPost(vm,b,it)}
  }
  Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.spacedBy(5.dp)){
   S("RATIO",ra[b],1f..20f," :1",Modifier.weight(1f)){uRa(vm,b,it)}
   S("KNEE",knee[b],0f..20f," dB",Modifier.weight(1f)){uKnee(vm,b,it)}
   S("ATTACK",at[b],1f..100f," ms",Modifier.weight(1f)){uAt(vm,b,it)}
   S("RELEASE",re[b],20f..500f," ms",Modifier.weight(1f)){uRe(vm,b,it)}
  }
  Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.spacedBy(4.dp)){
   listOf(
    Triple("CROSS 1",vm.crossoverFrequencies.getOrElse(0){120f},20f..1000f),
    Triple("CROSS 2",vm.crossoverFrequencies.getOrElse(1){2000f},100f..5000f),
    Triple("CROSS 3",vm.crossoverFrequencies.getOrElse(2){8000f},1000f..19500f),
    Triple("CROSS 4",vm.crossoverFrequencies.getOrElse(3){10000f},8000f..20000f)
   ).forEachIndexed{i,(label,value,range)->
    Column(Modifier.weight(1f).background(if(i==3)ZP.copy(alpha=.07f) else ZGRID,RoundedCornerShape(5.dp)).border(1.dp,if(i==3)ZP.copy(alpha=.45f) else ZBR,RoundedCornerShape(5.dp)).padding(horizontal=4.dp,vertical=3.dp)){
     Text(label,color=if(i==3)ZP else ZM,fontSize=7.sp,fontWeight=FontWeight.Bold)
     EditableBox("FREQ",value,"Hz",range.start,range.endInclusive,Modifier.fillMaxWidth()){vm.setCrossover(i,it)}
     Slider(value=value.coerceIn(range.start,range.endInclusive),onValueChange={vm.setCrossover(i,it)},valueRange=range,modifier=Modifier.height(25.dp),colors=SliderDefaults.colors(thumbColor=if(i==3)ZPK else ZP,activeTrackColor=if(i==3)ZPK else ZP,inactiveTrackColor=ZBR))
    }
   }
  }
  Row(verticalAlignment=Alignment.CenterVertically){Text("COMPRESSOR",color=ZM,fontSize=9.sp,modifier=Modifier.weight(1f));Switch(checked=vm.compressorMultibandEnabled,onCheckedChange={vm.compressorMultibandEnabled=it})}
 }
}

@Composable private fun LimCard(vm:EqViewModel){Card("LIMITADOR"){S("Threshold",vm.limiterThreshold,-12f..0f," dB"){vm.limiterThreshold=it};S("Attack",vm.limiterAttack,.1f..20f," ms"){vm.limiterAttack=it};S("Release",vm.limiterRelease,20f..500f," ms"){vm.limiterRelease=it};S("Ratio",vm.limiterRatio,1f..50f," :1"){vm.limiterRatio=it};S("Post Gain",vm.limiterPostGain,-12f..12f," dB"){vm.limiterPostGain=it};Row(verticalAlignment=Alignment.CenterVertically){Text("Activado",color=ZM,fontSize=9.sp,modifier=Modifier.weight(1f));Switch(checked=vm.limiterEnabled,onCheckedChange={vm.limiterEnabled=it})}}}
@Composable private fun Pipe(vm:EqViewModel){Card("AUDIO EFFECTS PIPELINE"){Text("1  MBC · Procesamiento multibanda",color=ZT,fontSize=10.sp);Text("2  PUNCH 35-65 Hz · Controlado de subgraves",color=ZT,fontSize=10.sp);Text("3  LIMITER · Protección final de picos",color=ZT,fontSize=10.sp);Text("DIRECT OUTPUT · ACTIVO",color=ZG,fontSize=10.sp,fontWeight=FontWeight.Bold)}}

@Composable private fun Filters(vm:EqViewModel){val b=vm.selectedBand();val t=listOf(EqBand.FilterType.PEAK to "PEAK",EqBand.FilterType.LOW_SHELF to "LOW",EqBand.FilterType.HIGH_SHELF to "HIGH",EqBand.FilterType.LOW_PASS to "LPF",EqBand.FilterType.HIGH_PASS to "HPF",EqBand.FilterType.BYPASS to "BYPASS");Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),horizontalArrangement=Arrangement.spacedBy(3.dp)){t.forEach{(x,l)->Text(l,color=if(b?.filterType==x)Color.Black else ZT,fontSize=8.sp,modifier=Modifier.background(if(b?.filterType==x) ZPK else ZSUR,RoundedCornerShape(6.dp)).border(1.dp,ZBR,RoundedCornerShape(6.dp)).clickable{vm.updateSelectedBand(filterType=x)}.padding(horizontal=8.dp,vertical=6.dp))}}}
@Composable
private fun BandEdit(vm: EqViewModel) {
    val b = vm.selectedBand() ?: return
    Card("BANDA ${vm.selectedBandIndex + 1}") {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            EditableBox("FREQ", b.frequency, "Hz", 1f, 30000f, Modifier.weight(1f)) { vm.updateSelectedBand(frequency = it) }
            EditableBox("GAIN", b.gain, "dB", -30f, 30f, Modifier.weight(1f)) { vm.updateSelectedBand(gain = it) }
            EditableBox("Q", b.q, "", .1f, 40f, Modifier.weight(1f)) { vm.updateSelectedBand(q = it) }
        }
        EditableBox("PREAMP", vm.preamp, "dB", -30f, 12f, Modifier.fillMaxWidth()) { vm.preamp = it }
    }
}

@Composable
private fun EditableBox(label:String,value:Float,unit:String,min:Float,max:Float,modifier:Modifier,onSet:(Float)->Unit){
    var show by remember { mutableStateOf(false) }
    Column(modifier.background(Color(0xFF0D0E13),RoundedCornerShape(6.dp)).border(1.dp,ZBR,RoundedCornerShape(6.dp)).clickable{show=true}.padding(7.dp)){
        Text(label,color=ZM,fontSize=8.sp)
        Text("${fmt(value)} $unit",color=ZPK,fontSize=12.sp,fontWeight=FontWeight.Bold)
    }
    if(show) NumberDialog(label,value,min,max,unit,{v->onSet(v);show=false},{show=false})
}

@Composable
private fun NumberDialog(title:String,value:Float,min:Float,max:Float,unit:String,onConfirm:(Float)->Unit,onCancel:()->Unit){
    var text by remember(value){mutableStateOf(fmt(value))}
    AlertDialog(onDismissRequest=onCancel,title={Text(title)},text={OutlinedTextField(value=text,onValueChange={text=it},singleLine=true,label={Text(if(unit.isEmpty())"Valor" else unit)})},confirmButton={TextButton(onClick={text.toFloatOrNull()?.let{onConfirm(it.coerceIn(min,max))}}){Text("OK")}},dismissButton={TextButton(onClick=onCancel){Text("Cancelar")}})
}

@Composable private fun Presets(vm:EqViewModel, punch:PunchViewModel? = null){
 Column(verticalArrangement=Arrangement.spacedBy(5.dp)){
  Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),horizontalArrangement=Arrangement.spacedBy(4.dp)){
   listOf("Flat" to {vm.applyPresetFlat()},"Zeus" to {vm.applyPresetZeusInfrabass()},"Bass Boost" to {vm.applyPresetBassBoost()},"Vocal Clear" to {vm.applyPresetVocalClear()},"Jazz" to {vm.applyPresetJazz()},"Bass-Treble" to {vm.applyPresetBassTreble()},"Acoustic" to {vm.applyPresetAcoustic()}).forEach{(n,a)->Text(n,color=if(n=="Infrabass")ZP else ZT,fontSize=9.sp,modifier=Modifier.background(ZSUR,RoundedCornerShape(6.dp)).clickable{a()}.padding(horizontal=9.dp,vertical=6.dp))}
  }
 }
}
@Composable private fun Bands(vm:EqViewModel){
 Column(verticalArrangement=Arrangement.spacedBy(4.dp)){
  Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),horizontalArrangement=Arrangement.spacedBy(3.dp)){
   vm.bands.forEachIndexed{i,b->Text("${i+1}\n${if(b.frequency>=1000)(b.frequency/1000).toString()+"k" else b.frequency.toInt().toString()}",color=if(i==vm.selectedBandIndex)Color.Black else ZT,fontSize=8.sp,textAlign=TextAlign.Center,modifier=Modifier.width(42.dp).background(if(i==vm.selectedBandIndex)b.color else ZSUR,RoundedCornerShape(5.dp)).border(1.dp,if(i==vm.selectedBandIndex)b.color else ZBR,RoundedCornerShape(5.dp)).clickable{vm.selectBand(i)}.padding(vertical=5.dp))}
  }
  Row(verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(5.dp)){
   Text("BANDAS ${vm.bands.size}/${EqViewModel.MAX_BANDS}",color=ZM,fontSize=9.sp,modifier=Modifier.weight(1f))
   Text("−",color=ZT,fontSize=18.sp,modifier=Modifier.background(ZSUR,RoundedCornerShape(6.dp)).clickable{vm.removeSelectedBand()}.padding(horizontal=10.dp,vertical=2.dp))
   Text("+ BANDA",color=Color.White,fontSize=9.sp,modifier=Modifier.background(ZP,RoundedCornerShape(6.dp)).clickable{vm.addBand()}.padding(horizontal=9.dp,vertical=6.dp))
  }
 }
}

@Composable private fun SavedPresetsCard(vm:EqViewModel, punch:PunchViewModel? = null){
  val autoEqContext = LocalContext.current
  val scope = rememberCoroutineScope()
 var names by remember(EqPrefs.namedRevision) { mutableStateOf(vm.namedPresetNames()) }
 var showSave by remember { mutableStateOf(false) }
 var name by remember { mutableStateOf("") }
 Card("MIS CONFIGURACIONES"){
  Row(verticalAlignment=Alignment.CenterVertically){
   Text("Guardar configuración con nombre",color=ZM,fontSize=9.sp,modifier=Modifier.weight(1f))
   Text("+ GUARDAR",color=Color.White,fontSize=9.sp,modifier=Modifier.background(ZG,RoundedCornerShape(6.dp)).clickable{showSave=true}.padding(horizontal=8.dp,vertical=6.dp))
  }
  names.forEach { preset ->
   Row(verticalAlignment=Alignment.CenterVertically){
    Text(preset,color=ZT,fontSize=9.sp,modifier=Modifier.weight(1f).clickable{vm.loadNamedPreset(preset, punch)})
    Text("CARGAR",color=ZP,fontSize=8.sp,modifier=Modifier.clickable{vm.loadNamedPreset(preset, punch)}.padding(4.dp))
    Text("×",color=ZPK,fontSize=14.sp,modifier=Modifier.clickable{vm.deleteNamedPreset(preset);names=vm.namedPresetNames()}.padding(4.dp))
   }
  }
  if(names.isEmpty()) Text("Aún no hay configuraciones guardadas.",color=ZM,fontSize=8.sp)
 }
 if(showSave){
  AlertDialog(onDismissRequest={showSave=false},title={Text("Guardar configuración")},text={OutlinedTextField(value=name,onValueChange={name=it},singleLine=true,label={Text("Nombre")})},
   confirmButton={TextButton(onClick={if(name.trim().isNotEmpty()){vm.saveNamedPreset(name, punch);names=vm.namedPresetNames();name="";showSave=false}}){Text("Guardar")}},
   dismissButton={TextButton(onClick={showSave=false}){Text("Cancelar")}})
 }
}

@Composable private fun AutoEqCard(vm:EqViewModel){
 var show by remember { mutableStateOf(false) }
 var query by remember { mutableStateOf("") }
 var loading by remember { mutableStateOf(false) }
 var error by remember { mutableStateOf<String?>(null) }
 val scope=rememberCoroutineScope()
 Card("AUTOEQ"){
  Row(verticalAlignment=Alignment.CenterVertically){
   Column(Modifier.weight(1f)){
    Text("Corrección de auriculares basada en AutoEQ",color=ZM,fontSize=9.sp)
    Text("${AutoEqRepository.models(LocalContext.current).size} modelos disponibles · perfil paramétrico",color=ZT,fontSize=9.sp)
   }
   Text("VER MODELOS",color=Color.White,fontSize=9.sp,modifier=Modifier.background(ZP,RoundedCornerShape(6.dp)).clickable{show=true;query="";error=null}.padding(horizontal=8.dp,vertical=6.dp))
  }
  if(error!=null) Text(error!!,color=ZPK,fontSize=8.sp)
 }
 if(show){
  val autoEqContext = LocalContext.current
  val scope = rememberCoroutineScope()
  AlertDialog(onDismissRequest={if(!loading)show=false},title={Text("AutoEQ · Lista de modelos")},text={
   Column(Modifier.heightIn(max=430.dp)){
    OutlinedTextField(value=query,onValueChange={query=it},singleLine=true,label={Text("Buscar modelo")},modifier=Modifier.fillMaxWidth())
    Spacer(Modifier.height(6.dp))
    androidx.compose.foundation.lazy.LazyColumn(Modifier.weight(1f)){
     items(AutoEqRepository.models(autoEqContext, query)){model->
      Row(Modifier.fillMaxWidth().clickable{
       if(!loading){loading=true;error=null;scope.launch{try{val profile=AutoEqRepository.load(autoEqContext, model);vm.applyAutoEqProfile(profile);show=false}catch(t:Throwable){error=t.message?:"No se pudo cargar AutoEQ"}finally{loading=false}}}
      }.padding(vertical=8.dp),verticalAlignment=Alignment.CenterVertically){
       Text(model.name,color=ZT,fontSize=9.sp,modifier=Modifier.weight(1f))
       Text(if(loading)"..." else "APLICAR",color=ZP,fontSize=8.sp)
      }
     }
    }
   }
  },confirmButton={TextButton(onClick={if(!loading)show=false}){Text(if(loading)"Cargando..." else "Cerrar")}})
 }
}

private fun uPre(v:EqViewModel,i:Int,x:Float){when(i){0->v.compMbPreGainLow=x;1->v.compMbPreGainLoMid=x;2->v.compMbPreGainHiMid=x;3->v.compMbPreGainHigh=x}}
private fun uPost(v:EqViewModel,i:Int,x:Float){when(i){0->v.compMbPostGainLow=x;1->v.compMbPostGainLoMid=x;2->v.compMbPostGainHiMid=x;3->v.compMbPostGainHigh=x}}
private fun uTh(v:EqViewModel,i:Int,x:Float){when(i){0->v.compMbThLow=x;1->v.compMbThLoMid=x;2->v.compMbThHiMid=x;3->v.compMbThHigh=x}}
private fun uRa(v:EqViewModel,i:Int,x:Float){when(i){0->v.compMbRatioLow=x;1->v.compMbRatioLoMid=x;2->v.compMbRatioHiMid=x;3->v.compMbRatioHigh=x}}
private fun uKnee(v:EqViewModel,i:Int,x:Float){when(i){0->v.compMbKneeLow=x;1->v.compMbKneeLoMid=x;2->v.compMbKneeHiMid=x;3->v.compMbKneeHigh=x}}
private fun uAt(v:EqViewModel,i:Int,x:Float){when(i){0->v.compMbAttackLow=x;1->v.compMbAttackLoMid=x;2->v.compMbAttackHiMid=x;3->v.compMbAttackHigh=x}}
private fun uRe(v:EqViewModel,i:Int,x:Float){when(i){0->v.compMbReleaseLow=x;1->v.compMbReleaseLoMid=x;2->v.compMbReleaseHiMid=x;3->v.compMbReleaseHigh=x}}

private fun fmt(v:Float):String = if (kotlin.math.abs(v) >= 1000f) "%.1fk".format(v/1000f) else "%.2f".format(v)

// ZEUS_UI_CONSOLE_V1
// Build trigger: keep UI changes on the fix branch.
