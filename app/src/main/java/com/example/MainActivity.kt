package com.example

import android.net.Uri
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.example.data.local.BitmapFileStore
import com.example.data.local.StudioDatabase
import com.example.data.local.StudioRepository
import com.example.export.AnimationExporter
import com.example.firebase.configureAppCheck
import com.example.ui.ai.AiAgentEntryScreen
import com.example.ui.projects.ProjectsScreen
import com.example.ui.projects.ProjectsViewModel
import com.example.ui.studio.StudioScreen
import com.example.ui.studio.StudioViewModel
import com.example.ui.theme.FrameCraftTheme
import com.google.firebase.firestore.FirebaseFirestore

const val ROUTE_HOME = "home"
const val ROUTE_STUDIO = "studio/{projectId}?autoExport={autoExport}"
const val ROUTE_AI_AGENT = "ai_agent"

class MainActivity : ComponentActivity() {
  override fun onCreate(savedInstanceState: Bundle?) {
    super.onCreate(savedInstanceState)

    // Required: Configure App Check with launch intent before any UI or ViewModels
    configureAppCheck(this, intent)

    enableEdgeToEdge()
    setContent {
      FrameCraftTheme {
        FrameCraftApp()
      }
    }
  }
}

@Composable
fun FrameCraftApp() {
  val context = LocalContext.current.applicationContext
  val bitmapStore = remember(context) { BitmapFileStore(context) }
  val database = remember(context) { StudioDatabase.getInstance(context) }
  val studioRepository = remember(database, bitmapStore) {
    StudioRepository(database.studioDao(), bitmapStore)
  }
  val exporter = remember(context, bitmapStore) { AnimationExporter(context, bitmapStore) }
  val firestoreDb = remember(context) {
    FirebaseFirestore.getInstance(context.getString(R.string.firestore_database_id))
  }

  val navController = rememberNavController()
  var pendingImportUris by remember { mutableStateOf<List<Uri>>(emptyList()) }

  NavHost(navController = navController, startDestination = ROUTE_HOME) {
    composable(ROUTE_HOME) {
      val projectsVm: ProjectsViewModel =
        viewModel(factory = ProjectsViewModel.provideFactory(studioRepository))
      ProjectsScreen(
        viewModel = projectsVm,
        onOpenProject = { projectId ->
          navController.navigate("studio/$projectId?autoExport=false")
        },
        onCreateAndImportImages = { projectId, uris ->
          pendingImportUris = uris
          navController.navigate("studio/$projectId?autoExport=false")
        },
        onOpenAiAgent = { navController.navigate(ROUTE_AI_AGENT) },
      )
    }

    composable(
      route = ROUTE_STUDIO,
      arguments =
        listOf(
          navArgument("projectId") { type = NavType.StringType },
          navArgument("autoExport") {
            type = NavType.BoolType
            defaultValue = false
          },
        ),
    ) { backStackEntry ->
      val projectId = backStackEntry.arguments?.getString("projectId") ?: return@composable
      val autoExport = backStackEntry.arguments?.getBoolean("autoExport") ?: false
      val studioVm: StudioViewModel =
        viewModel(
          key = projectId,
          factory = StudioViewModel.provideFactory(projectId, studioRepository, exporter, autoExport),
        )
      StudioScreen(
        viewModel = studioVm,
        initialImportUris = pendingImportUris,
        onConsumeInitialUris = { pendingImportUris = emptyList() },
        onBack = { navController.popBackStack() },
      )
    }

    composable(ROUTE_AI_AGENT) {
      AiAgentEntryScreen(
        studioRepository = studioRepository,
        firestoreDb = firestoreDb,
        onOpenProject = { projectId, autoExport ->
          navController.navigate("studio/$projectId?autoExport=$autoExport") {
            popUpTo(ROUTE_HOME)
          }
        },
        onBack = { navController.popBackStack() },
      )
    }
  }
}
