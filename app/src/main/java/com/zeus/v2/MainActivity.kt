package com.zeus.v2

import android.Manifest
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.ServiceConnection
import android.content.pm.PackageManager
import android.media.projection.MediaProjectionManager
import android.media.MediaPlayer
import android.view.SurfaceHolder
import android.view.SurfaceView
import android.os.Build
import android.os.Bundle
import android.os.IBinder
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.ui.Alignment
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.core.content.ContextCompat
import androidx.lifecycle.viewmodel.compose.viewModel
import kotlinx.coroutines.delay

class MainActivity : ComponentActivity() {
    private var audioService: AudioEngineService? = null
    private var bound = false
    private var pendingEngineVm: EqViewModel? = null
    private val connection = object : ServiceConnection {
        override fun onServiceConnected(name: ComponentName?, service: IBinder?) { audioService = (service as AudioEngineService.LocalBinder).getService(); bound = true }
        override fun onServiceDisconnected(name: ComponentName?) { audioService = null; bound = false }
    }
    private val requestPermissionLauncher = registerForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { p -> if (!p.values.all { it }) Toast.makeText(this, "Se necesitan permisos de audio para el procesamiento y Spectrum en tiempo real", Toast.LENGTH_LONG).show() }
    private val playbackCaptureLauncher = registerForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
        val vm = pendingEngineVm
        pendingEngineVm = null
        if (result.resultCode != android.app.Activity.RESULT_OK || result.data == null) {
            Toast.makeText(this, "PCM Atmos no se inició: permiso de captura cancelado", Toast.LENGTH_LONG).show()
            return@registerForActivityResult
        }
        startEngineService(vm, result.resultCode, result.data)
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        try {
            setContent {
                var showSplash by remember { mutableStateOf(true) }
                if (showSplash) {
                    ZeusSplash {
                        // Give SurfaceView/MediaPlayer a moment to detach before building
                        // the full Compose console. This avoids the splash-to-UI crash.
                        android.os.Handler(android.os.Looper.getMainLooper()).postDelayed({
                            if (!isFinishing && !isDestroyed) {
                                showSplash = false
                                android.os.Handler(android.os.Looper.getMainLooper()).postDelayed({
                                    if (!isFinishing && !isDestroyed) requestNeededPermissions()
                                }, 250L)
                            }
                        }, 120L)
                    }
                } else {
                    ComposeRoot()
                }
            }
        } catch (e: Throwable) {
            android.util.Log.e("ZeusMain", "onCreate fatal: " + android.util.Log.getStackTraceString(e))
            Toast.makeText(this, "Error: " + e.javaClass.simpleName, Toast.LENGTH_LONG).show()
        }
    }

    @Composable
    private fun ZeusSplash(onFinished: () -> Unit) {
        val context = this
        val finished = remember { java.util.concurrent.atomic.AtomicBoolean(false) }
        val finishOnce = remember(onFinished) {
            {
                if (finished.compareAndSet(false, true)) {
                    context.runOnUiThread { onFinished() }
                }
            }
        }

        Box(
            modifier = Modifier.fillMaxSize(),
            contentAlignment = Alignment.Center
        ) {
            AndroidView(
                factory = {
                    SurfaceView(context).apply {
                        setBackgroundColor(android.graphics.Color.BLACK)
                        holder.addCallback(object : SurfaceHolder.Callback {
                            private var player: MediaPlayer? = null
                            private var tempVideo: java.io.File? = null
                            private val handler = android.os.Handler(android.os.Looper.getMainLooper())

                            override fun surfaceCreated(surface: SurfaceHolder) {
                                Thread {
                                    runCatching {
                                        val file = java.io.File(context.cacheDir, "zeus_splash.mp4")
                                        context.assets.open(
                                            "ui_reference/Screen_Recording_20261002_100912_Google_1.mp4"
                                        ).use { input ->
                                            java.io.FileOutputStream(file).use { output -> input.copyTo(output) }
                                        }
                                        tempVideo = file
                                        context.runOnUiThread {
                                            if (finished.get()) return@runOnUiThread
                                            player = MediaPlayer().apply {
                                                setDataSource(file.absolutePath)
                                                setDisplay(surface)
                                                isLooping = false
                                                setOnPreparedListener { mp ->
                                                    if (!finished.get()) {
                                                        mp.start()
                                                        handler.postDelayed({ finishOnce() }, 3500L)
                                                    }
                                                }
                                                setOnCompletionListener { finishOnce() }
                                                setOnErrorListener { _, what, extra ->
                                                    android.util.Log.e("ZeusSplash", "Video error what=$what extra=$extra")
                                                    finishOnce()
                                                    true
                                                }
                                                prepareAsync()
                                            }
                                        }
                                    }.onFailure { error ->
                                        android.util.Log.e("ZeusSplash", "Could not load splash video", error)
                                        finishOnce()
                                    }
                                }.start()
                            }

                            override fun surfaceChanged(
                                surface: SurfaceHolder,
                                format: Int,
                                width: Int,
                                height: Int
                            ) = Unit

                            override fun surfaceDestroyed(surface: SurfaceHolder) {
                                handler.removeCallbacksAndMessages(null)
                                player?.runCatching {
                                    if (isPlaying) stop()
                                    reset()
                                    release()
                                }
                                player = null
                                tempVideo?.delete()
                                tempVideo = null
                            }
                        })
                    }
                },
                modifier = Modifier.fillMaxSize()
            )
        }
    }

    @Composable private fun ComposeRoot() {
        val vm: EqViewModel = viewModel(factory = EqViewModel.Factory)
        val punch: PunchViewModel = viewModel()
        val exportLauncher = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/json")) { uri ->
            if (uri != null) runCatching {
                contentResolver.openOutputStream(uri)?.use { it.write(vm.toSettings(punch).toJson().toByteArray(Charsets.UTF_8)) } ?: error("No se pudo abrir el archivo")
                Toast.makeText(this@MainActivity, "Configuración exportada", Toast.LENGTH_SHORT).show()
            }.onFailure { Toast.makeText(this@MainActivity, "No se pudo exportar: ${it.message ?: "Error desconocido"}", Toast.LENGTH_LONG).show() }
        }
        val importLauncher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
            if (uri != null) runCatching {
                val json = contentResolver.openInputStream(uri)?.bufferedReader(Charsets.UTF_8)?.use { it.readText() } ?: error("No se pudo leer el archivo")
                val settings = EqSettings.fromJson(json)
                vm.loadFrom(settings)
                punch.updateBassMono(settings.bassMono)
                punch.updateBassAmount(settings.bassAmount)
                punch.updatePunchAmount(settings.bassPunch)
                punch.updateBassHarmonics(settings.bassHarmonics)
                punch.updateEpicenterAmount(settings.epicenterAmount)
                punch.updateEpicenterDrive(settings.epicenterDrive)
                punch.updateEpicenterDepth(settings.epicenterDepth)
                punch.updateEpicenterHarmonics(settings.epicenterHarmonics)
                punch.updateEpicenterFrequency(settings.epicenterFrequency)
                punch.updateEpicenterSweep(settings.epicenterSweep)
                vm.saveSettings()
                punch.save()
                audioService?.audioEngine?.let { e ->
                    e.settings = vm.toSettings(punch)
                    e.setBands(vm.bands.toList())
                    e.setSubBoost(vm.subBoost)
                    e.setPunch(punch.amount)
                    e.setBassControls(punch.bassAmount, punch.bassMono, punch.bassHarmonics, punch.bassFrequencyHz)
                    e.setHiResEnabled(vm.hiResEnabled)
                    e.setHiResEpicenterEnabled(vm.hiResEpicenterEnabled)
                    e.applyAll()
                }
                Toast.makeText(this@MainActivity, "Configuración importada y aplicada", Toast.LENGTH_SHORT).show()
            }.onFailure { Toast.makeText(this@MainActivity, "No se pudo importar: ${it.message ?: "JSON inválido"}", Toast.LENGTH_LONG).show() }
        }

        LaunchedEffect(Unit) { vm.loadSavedIfAny(); punch.loadSaved() }
        LaunchedEffect(Unit) { while (true) { audioService?.audioEngine?.let { e -> vm.spectrum = e.spectrumData.copyOf(); vm.isEngineRunning = e.isEnabled; punch.updateMeters(e.splMasterRmsDbfs, e.splPeakDbfs, e.splSubRmsDbfs, e.splEpicenterRmsDbfs) }; delay(50) } }
        LaunchedEffect(audioService) { audioService?.audioEngine?.let { e -> e.settings = vm.toSettings(punch); e.setSubFrequency(vm.subFrequencyHz); e.setPunch(punch.amount); e.setBassControls(punch.bassAmount,punch.bassMono,punch.bassHarmonics,punch.bassFrequencyHz); e.setEpicenterControls(punch.epicenterAmount,punch.epicenterDrive,punch.epicenterDepth,punch.epicenterHarmonics,punch.epicenterFrequencyHz,punch.epicenterSweepHz); e.setEpicenterHeadphoneMode(punch.epicenterHeadphoneMode); e.setHiResEnabled(vm.hiResEnabled); e.setHiResEpicenterEnabled(vm.hiResEpicenterEnabled); e.applyAll() } }
        LaunchedEffect(vm.bands.toList(), vm.subBoost, vm.subFrequencyHz, punch.amount, punch.bassAmount, punch.bassFrequencyHz, punch.bassMono, punch.bassHarmonics, punch.epicenterAmount, punch.epicenterDrive, punch.epicenterDepth, punch.epicenterHarmonics, punch.epicenterFrequencyHz, punch.epicenterSweepHz, punch.epicenterHeadphoneMode) { audioService?.audioEngine?.setBands(vm.bands.toList()); audioService?.audioEngine?.setSubBoost(vm.subBoost); audioService?.audioEngine?.setSubFrequency(vm.subFrequencyHz); audioService?.audioEngine?.setPunch(punch.amount); audioService?.audioEngine?.setBassControls(punch.bassAmount,punch.bassMono,punch.bassHarmonics,punch.bassFrequencyHz); audioService?.audioEngine?.setEpicenterControls(punch.epicenterAmount,punch.epicenterDrive,punch.epicenterDepth,punch.epicenterHarmonics,punch.epicenterFrequencyHz,punch.epicenterSweepHz); audioService?.audioEngine?.setEpicenterHeadphoneMode(punch.epicenterHeadphoneMode) }
        LaunchedEffect(punch.epicenterEnabled, punch.subSismoEnabled, punch.bassPunchEnabled) { audioService?.audioEngine?.setEpicenterEnabled(punch.epicenterEnabled); audioService?.audioEngine?.setSubSismoEnabled(punch.subSismoEnabled); audioService?.audioEngine?.setBassPunchEnabled(punch.bassPunchEnabled) }
        LaunchedEffect(vm.preamp, vm.headroomTrim) { audioService?.audioEngine?.setPreGain(vm.preamp + vm.headroomTrim) }
        LaunchedEffect(vm.hiResEnabled) { audioService?.audioEngine?.setHiResEnabled(vm.hiResEnabled) }
        LaunchedEffect(vm.hiResEpicenterEnabled) { audioService?.audioEngine?.setHiResEpicenterEnabled(vm.hiResEpicenterEnabled) }
        LaunchedEffect(vm.spatialEnabled, vm.spatialWidth) { audioService?.audioEngine?.setSpatialEnabled(vm.spatialEnabled); audioService?.audioEngine?.setSpatialWidth(vm.spatialWidth) }
        LaunchedEffect(vm.pipelineEnabled,vm.lowShelfEnabled,vm.peakBandsEnabled,vm.highShelfEnabled) { audioService?.audioEngine?.setPipelineTags(vm.pipelineEnabled,vm.lowShelfEnabled,vm.peakBandsEnabled,vm.highShelfEnabled) }
        LaunchedEffect(vm.limiterEnabled,vm.limiterThreshold,vm.limiterAttack,vm.limiterRelease,vm.limiterRatio,vm.limiterPostGain) { audioService?.audioEngine?.setLimiter(vm.limiterEnabled,vm.limiterThreshold,vm.limiterAttack,vm.limiterRelease,vm.limiterRatio,vm.limiterPostGain) }
        LaunchedEffect(vm.compressorMultibandEnabled,vm.crossoverFrequencies.toList(),vm.compMbThLow,vm.compMbThLoMid,vm.compMbThHiMid,vm.compMbThHigh,vm.compMbRatioLow,vm.compMbRatioLoMid,vm.compMbRatioHiMid,vm.compMbRatioHigh,vm.compMbKneeLow,vm.compMbKneeLoMid,vm.compMbKneeHiMid,vm.compMbKneeHigh,vm.compMbAttackLow,vm.compMbAttackLoMid,vm.compMbAttackHiMid,vm.compMbAttackHigh,vm.compMbReleaseLow,vm.compMbReleaseLoMid,vm.compMbReleaseHiMid,vm.compMbReleaseHigh,vm.compMbPostGainLow,vm.compMbPostGainLoMid,vm.compMbPostGainHiMid,vm.compMbPostGainHigh,vm.compMbPreGainLow,vm.compMbPreGainLoMid,vm.compMbPreGainHiMid,vm.compMbPreGainHigh) { audioService?.audioEngine?.setCompressor(enabled=vm.compressorMultibandEnabled,cross1=vm.crossoverFrequencies.getOrElse(0){180f},cross2=vm.crossoverFrequencies.getOrElse(1){1800f},cross3=vm.crossoverFrequencies.getOrElse(2){8000f},cross4=vm.crossoverFrequencies.getOrElse(3){20000f},thLow=vm.compMbThLow,thLoMid=vm.compMbThLoMid,thHiMid=vm.compMbThHiMid,thHigh=vm.compMbThHigh,ratioLow=vm.compMbRatioLow,ratioLoMid=vm.compMbRatioLoMid,ratioHiMid=vm.compMbRatioHiMid,ratioHigh=vm.compMbRatioHigh,kneeLow=vm.compMbKneeLow,kneeLoMid=vm.compMbKneeLoMid,kneeHiMid=vm.compMbKneeHiMid,kneeHigh=vm.compMbKneeHigh,attackLow=vm.compMbAttackLow,attackLoMid=vm.compMbAttackLoMid,attackHiMid=vm.compMbAttackHiMid,attackHigh=vm.compMbAttackHigh,releaseLow=vm.compMbReleaseLow,releaseLoMid=vm.compMbReleaseLoMid,releaseHiMid=vm.compMbReleaseHiMid,releaseHigh=vm.compMbReleaseHigh,postGainLow=vm.compMbPostGainLow,postGainLoMid=vm.compMbPostGainLoMid,postGainHiMid=vm.compMbPostGainHiMid,postGainHigh=vm.compMbPostGainHigh,preGainLow=vm.compMbPreGainLow,preGainLoMid=vm.compMbPreGainLoMid,preGainHiMid=vm.compMbPreGainHiMid,preGainHigh=vm.compMbPreGainHigh) }
        MaterialTheme(colorScheme=darkColorScheme(primary=Color(0xFFFF6B9E),secondary=Color(0xFF9B59B6),background=Color(0xFF0D0D12),surface=Color(0xFF0D0D12),onPrimary=Color.White,onBackground=Color(0xFFECECEE),onSurface=Color(0xFFECECEE))) {
            Surface(Modifier,color=Color(0xFF0D0D12)) { ZeusStudioScreenV2(vm,punch,{toggleEngine(vm)},{vm.saveSettings();punch.save();Toast.makeText(this@MainActivity,"Configuración guardada",Toast.LENGTH_SHORT).show()},{exportLauncher.launch(ConfigFileRepository.fileNameForExport())},{importLauncher.launch(arrayOf("application/json","text/json","text/plain"))}) }
        }
    }
    private fun toggleEngine(vm:EqViewModel){
        if(vm.isEngineRunning){
            try{audioService?.audioEngine?.setEnabled(false)}catch(_:Exception){}
            try{stopService(Intent(this,AudioEngineService::class.java))}catch(_:Exception){}
            if(bound){try{unbindService(connection)}catch(_:Exception){};bound=false}
            audioService=null;vm.isEngineRunning=false;return
        }
        if(Build.VERSION.SDK_INT>=Build.VERSION_CODES.Q){
            pendingEngineVm=vm
            try{
                val manager=getSystemService(MediaProjectionManager::class.java)
                playbackCaptureLauncher.launch(manager.createScreenCaptureIntent())
            }catch(e:Exception){pendingEngineVm=null;Toast.makeText(this,"No se pudo solicitar captura PCM: ${e.message}",Toast.LENGTH_LONG).show()}
        }else startEngineService(vm,-1,null)
    }
    private fun startEngineService(vm:EqViewModel?,projectionResultCode:Int,projectionData:Intent?){
        val intent=Intent(this,AudioEngineService::class.java)
        if(projectionData!=null){intent.putExtra(AudioEngineService.EXTRA_PROJECTION_RESULT,projectionResultCode);intent.putExtra(AudioEngineService.EXTRA_PROJECTION_DATA,projectionData)}
        try{
            if(Build.VERSION.SDK_INT>=Build.VERSION_CODES.O)startForegroundService(intent)else startService(intent)
            bindService(intent,connection,Context.BIND_AUTO_CREATE)
            vm?.isEngineRunning=true
            Toast.makeText(this,if(projectionData!=null)"Zeus PCM Atmos activado" else "Zeus EQ Pro18 activado",Toast.LENGTH_SHORT).show()
        }catch(e:Exception){vm?.isEngineRunning=false;Toast.makeText(this,"No se pudo iniciar el motor: ${e.message}",Toast.LENGTH_LONG).show()}
    }
    private fun requestNeededPermissions(){val permissions=mutableListOf(Manifest.permission.MODIFY_AUDIO_SETTINGS,Manifest.permission.RECORD_AUDIO);if(Build.VERSION.SDK_INT>=Build.VERSION_CODES.TIRAMISU)permissions.add(Manifest.permission.POST_NOTIFICATIONS);val toRequest=permissions.filter{ContextCompat.checkSelfPermission(this,it)!=PackageManager.PERMISSION_GRANTED};if(toRequest.isNotEmpty())requestPermissionLauncher.launch(toRequest.toTypedArray())}
    override fun onStart(){super.onStart()}; override fun onStop(){super.onStop();if(bound){try{unbindService(connection)}catch(_:Exception){};bound=false}}
}
