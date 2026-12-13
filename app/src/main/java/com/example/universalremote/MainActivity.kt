package com.example.universalremote

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.appcompat.app.AppCompatDelegate
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.res.stringResource
import androidx.core.os.LocaleListCompat
import androidx.navigation.NavHostController
import androidx.navigation.compose.*
import com.example.universalremote.core.discovery.*
import com.example.universalremote.core.model.ProtocolId
import com.example.universalremote.drivers.midea.MideaUdpDiscovery
import kotlinx.coroutines.launch

class MainActivity : ComponentActivity() { override fun onCreate(state: Bundle?) { super.onCreate(state); setContent { UniversalRemoteApp() } } }
private val Obsidian=Color(0xFF080B12); private val SolidSurface=Color(0xFF1B2435); private val Cyan=Color(0xFF7DD3FC); private val ButtonSurface=Color(0xFF2A3955)
@Composable fun UniversalRemoteApp(){MaterialTheme(colorScheme=darkColorScheme(background=Obsidian,surface=SolidSurface,primary=ButtonSurface,onPrimary=Cyan,secondary=Color(0xFF33496B),onSecondary=Cyan,outline=Color.White.copy(.28f))){val nav=rememberNavController();Scaffold(containerColor=Obsidian,bottomBar={NavBar(nav)}){p->NavHost(nav,"remote",Modifier.padding(p)){composable("remote"){RemoteScreen()};composable("trackpad"){TrackpadScreen()};composable("ac"){AcScreen()};composable("devices"){DevicesScreen()}}}}}
@Composable private fun SurfaceCard(modifier:Modifier=Modifier,content:@Composable ColumnScope.()->Unit){Card(modifier.padding(8.dp),shape=RoundedCornerShape(22.dp),colors=CardDefaults.cardColors(containerColor=SolidSurface),border=ButtonDefaults.outlinedButtonBorder){Column(Modifier.padding(18.dp),content=content)}}
@Composable private fun NavBar(nav:NavHostController){Row(Modifier.fillMaxWidth().padding(16.dp).height(64.dp),Arrangement.SpaceEvenly,Alignment.CenterVertically){listOf("remote" to R.string.remote,"trackpad" to R.string.trackpad,"ac" to R.string.ac,"devices" to R.string.devices).forEach{(route,label)->TextButton({nav.navigate(route){launchSingleTop=true}},shape=CircleShape){Text(stringResource(label))}}}}
@Composable private fun RemoteScreen(){Column(Modifier.fillMaxSize().padding(16.dp)){Text("Living room",style=MaterialTheme.typography.headlineSmall);Text("TV • Tizen WSS • Ready",color=Cyan);SurfaceCard(Modifier.fillMaxWidth()){Row(Modifier.fillMaxWidth(),Arrangement.SpaceBetween){Button({}){Text("Power")};OutlinedButton({}){Text("Input")};OutlinedButton({}){Text("Mute")}};Spacer(Modifier.height(14.dp));Column(horizontalAlignment=Alignment.CenterHorizontally,modifier=Modifier.fillMaxWidth()){Button({}){Text("▲")};Row(verticalAlignment=Alignment.CenterVertically){Button({}){Text("◀")};Button({}){Text("OK")};Button({}){Text("▶")}};Button({}){Text("▼")}};Spacer(Modifier.height(12.dp));Row(Modifier.fillMaxWidth(),Arrangement.SpaceEvenly){OutlinedButton({}){Text("Back")};OutlinedButton({}){Text("Home")};OutlinedButton({}){Text("Menu")};OutlinedButton({}){Text("Info")}};Spacer(Modifier.height(12.dp));Row(Modifier.fillMaxWidth(),Arrangement.SpaceEvenly){Button({}){Text("Vol +")};Button({}){Text("Vol −")};Button({}){Text("Ch +")};Button({}){Text("Ch −")}}}}}
@Composable private fun TrackpadScreen(){Column(Modifier.fillMaxSize().padding(16.dp)){Text("Trackpad",style=MaterialTheme.typography.headlineSmall);SurfaceCard(Modifier.fillMaxWidth().weight(1f)){Box(Modifier.fillMaxSize(),Alignment.Center){Text("Swipe to navigate • Tap to select",color=Cyan)}};SurfaceCard(Modifier.fillMaxWidth()){OutlinedTextField("",{},Modifier.fillMaxWidth(),placeholder={Text("Type on TV")});Button({},Modifier.fillMaxWidth()){Text("Send text")}}}}
@Composable private fun AcScreen(){Column(Modifier.fillMaxSize().padding(16.dp)){Text("Air conditioner",style=MaterialTheme.typography.headlineSmall);SurfaceCard(Modifier.fillMaxWidth()){Box(Modifier.fillMaxWidth().height(210.dp),Alignment.Center){Text("24°C",style=MaterialTheme.typography.displayMedium,color=Cyan)};Row(Modifier.fillMaxWidth(),Arrangement.SpaceEvenly){listOf("Cool","Dry","Fan","Auto").forEach{OutlinedButton({}){Text(it)}}}}}}
@Composable private fun DevicesScreen(){val context=LocalContext.current;val scope=rememberCoroutineScope();var scanning by remember{mutableStateOf(false)};var count by remember{mutableStateOf(0)};var ip by remember{mutableStateOf("")};Column(Modifier.fillMaxSize().padding(16.dp)){Text("Devices & Finder",style=MaterialTheme.typography.headlineSmall);Text("Find Samsung, Sony, Roku, LG, Apple TV, Android TV, Fire TV, and Midea devices on your network.",color=Color.LightGray);SurfaceCard(Modifier.fillMaxWidth()){Text(if(scanning)"Searching network…" else "$count device(s) found",color=Cyan);Button({scope.launch{scanning=true;count=NetworkDiscovery(listOf(NsdDiscovery(context),SsdpDiscovery(),object:DiscoverySource{override suspend fun discover()=MideaUdpDiscovery().discover()})).scan().size;scanning=false}},enabled=!scanning){Text("Find devices")};OutlinedTextField(ip,{ip=it},label={Text("Manual IP")},singleLine=true);Button({if(ip.isNotBlank())scope.launch{count=NetworkDiscovery(listOf(ManualIpDiscovery(ip,ProtocolId.FIRE_TV))).scan().size}},enabled=ip.isNotBlank()){Text("Add Fire TV / non-Tizen device")};Text("Language",color=Cyan);Row{listOf("en","es","fr","pt","de","ja").forEach{code->TextButton({AppCompatDelegate.setApplicationLocales(LocaleListCompat.forLanguageTags(code))}){Text(code.uppercase())}}}};SurfaceCard(Modifier.fillMaxWidth()){Text("Connection Doctor");listOf("DISCOVERY","PORT_PROBE","TCP_CONNECTION","TLS_HANDSHAKE","PAIRING_AUTH","COMMAND_SEND").forEach{Text("✓ $it",color=Color.LightGray)}}}}
