package com.example.foodresque

import android.Manifest
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.camera.core.CameraSelector
import androidx.camera.core.ImageCapture
import androidx.camera.core.ImageCaptureException
import androidx.camera.view.LifecycleCameraController
import androidx.camera.view.PreviewView
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import java.io.File
import com.example.foodresque.data.AppDatabase
import com.example.foodresque.data.FoodItem
import kotlinx.coroutines.launch
import android.util.Log
import androidx.compose.ui.draw.clipToBounds
import com.example.foodresque.device.CameraHandler
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import androidx.compose.ui.draw.clipToBounds

class RecordFoodActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        setContent {
            MaterialTheme {
                RecordFoodScreen(
                    onHomeClick = { finish() }
                )
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun RecordFoodScreen(onHomeClick: () -> Unit) {

    val context = LocalContext.current
    val activity = context as ComponentActivity
    val foodDao = remember {
        AppDatabase.getDatabase(context).foodDao()
    }

    val scope = rememberCoroutineScope()

    var foodName by rememberSaveable { mutableStateOf("") }
    var foodSelectCategory by rememberSaveable { mutableStateOf("") }
    var quantity by rememberSaveable { mutableStateOf("") }
    var foodInputExDate by rememberSaveable { mutableStateOf("") }

    var menuExpanded by rememberSaveable { mutableStateOf(false) }
    var message by rememberSaveable { mutableStateOf("") }
    var showCamera by rememberSaveable { mutableStateOf(false) }

    var foodPhoto by remember {
        mutableStateOf<Bitmap?>(null)
    }

    val sageGreen = Color(0xFF738678)

    //food category
    val foodCategories = listOf(
        "Vegetables", "Fruits", "Dairy", "Meat",
        "Seafood", "Grains", "Others"
    )

    //camera permission
    val cameraController = remember {
        LifecycleCameraController(context)
    }

    cameraController.cameraSelector =
        CameraSelector.DEFAULT_BACK_CAMERA

    DisposableEffect(cameraController) {
        cameraController.bindToLifecycle(activity)

        onDispose {
            cameraController.unbind()
        }
    }

    val cameraPermissionLauncher =
        rememberLauncherForActivityResult(
            ActivityResultContracts.RequestPermission()
        ) { granted ->

            if (granted) {
                showCamera = true
                message = ""
            } else {
                message = "Camera permission is required to take a photo."
            }
        }

    //title
    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Add Food Item") },
                navigationIcon = {
                    IconButton(onClick = onHomeClick) {
                        Text(
                            text = "←",
                            fontSize = 28.sp,
                            color = sageGreen
                        )
                    }
                }
            )
        }
    ) { innerPadding ->

        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .padding(20.dp)
                .verticalScroll(rememberScrollState()),

            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {

            //input
            Text(
                text = "Food Information",
                style = MaterialTheme.typography.titleMedium
            )

            OutlinedTextField(
                value = foodName,
                onValueChange = { foodName = it },
                label = { Text("Food Name") },
                modifier = Modifier.fillMaxWidth(),
                singleLine = true
            )

            Box(modifier = Modifier.fillMaxWidth()) {

                OutlinedTextField(
                    value = foodSelectCategory,
                    onValueChange = {},
                    readOnly = true,
                    label = { Text("Food Category") },
                    placeholder = { Text("Select category") },
                    trailingIcon = {
                        IconButton(
                            onClick = {
                                menuExpanded = true
                            }
                        ) {
                            Text("⌄", color = sageGreen)
                        }
                    },
                    modifier = Modifier.fillMaxWidth(),
                    singleLine = true
                )

                DropdownMenu(
                    expanded = menuExpanded,
                    onDismissRequest = {
                        menuExpanded = false
                    }
                ) {
                    foodCategories.forEach { category ->

                        DropdownMenuItem(
                            text = { Text(category) },
                            onClick = {
                                foodSelectCategory = category
                                menuExpanded = false
                            }
                        )
                    }
                }
            }

            OutlinedTextField(
                value = quantity,
                onValueChange = { quantity = it },
                label = { Text("Quantity") },
                placeholder = { Text("e.g. 2") },
                modifier = Modifier.fillMaxWidth(),
                singleLine = true
            )

            OutlinedTextField(
                value = foodInputExDate,
                onValueChange = { foodInputExDate = it },
                label = { Text("Expiry Date") },
                placeholder = { Text("DD/MM/YYYY") },
                modifier = Modifier.fillMaxWidth(),
                singleLine = true
            )

            Text(
                text = "Not sure about the expiry date?",
                style = MaterialTheme.typography.bodySmall,
                color = Color.Gray
            )

            //camera
            Button(
                onClick = {
                    val permissionGranted =
                        ContextCompat.checkSelfPermission(
                            context,
                            Manifest.permission.CAMERA
                        ) == PackageManager.PERMISSION_GRANTED

                    if (permissionGranted) {
                        showCamera = true
                    } else {
                        cameraPermissionLauncher.launch(
                            Manifest.permission.CAMERA
                        )
                    }
                },
                modifier = Modifier.fillMaxWidth(),
                colors = ButtonDefaults.buttonColors(
                    containerColor = Color(0xFFE9EFEA),
                    contentColor = sageGreen
                )
            ) {
                Text("Take photo of your food")
            }

            if (showCamera) {

                AndroidView(
                    factory = { viewContext ->
                        PreviewView(viewContext).apply {
                            implementationMode = PreviewView.ImplementationMode.COMPATIBLE
                            scaleType= PreviewView.ScaleType.FILL_CENTER
                            controller = cameraController
                        }
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(220.dp)
                        .clipToBounds()
                )

                Button(
                    onClick = {
                        val photoFile = File(
                            context.cacheDir,
                            "food_photo.jpg"
                        )

                        val outputOptions =
                            ImageCapture.OutputFileOptions.Builder(
                                photoFile
                            ).build()

                        cameraController.takePicture(
                            outputOptions,
                            ContextCompat.getMainExecutor(context),

                            object : ImageCapture.OnImageSavedCallback {

                                override fun onImageSaved(
                                    outputFileResults:
                                    ImageCapture.OutputFileResults
                                ) {
                                    foodPhoto =
                                        BitmapFactory.decodeFile(
                                            photoFile.absolutePath
                                        )

                                    showCamera = false
                                    message = "Photo captured!"
                                }

                                override fun onError(
                                    exception: ImageCaptureException
                                ) {
                                    message = "Unable to capture photo."
                                }
                            }
                        )
                    },
                    modifier = Modifier.fillMaxWidth(),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = sageGreen
                    )
                ) {
                    Text("Take Photo")
                }

                TextButton(
                    onClick = {
                        showCamera = false
                    }
                ) {
                    Text("Cancel", color = sageGreen)
                }
            }

            foodPhoto?.let { photo ->

                Text(
                    text = "Food Photo Preview",
                    style = MaterialTheme.typography.titleSmall
                )

                Image(
                    bitmap = photo.asImageBitmap(),
                    contentDescription = "Take food photo",
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(150.dp),
                    contentScale = ContentScale.Crop
                )

                TextButton(
                    onClick = {
                        foodPhoto = null
                        showCamera = true
                    }
                ) {
                    Text("Retake Photo", color = sageGreen)
                }
            }


            //validation message (shown above the Save button so it is always visible)
            if (message != "") {
                Text(
                    text = message,
                    color = if (message == "Food information is saved!" || message == "Photo captured!") {
                        Color(0xFF738678)
                    } else {
                        Color.Red
                    }
                )
            }

            //save food button
            Button(
                onClick = {
                    message = foodValidation.foodCheckValid(
                        foodName,
                        foodSelectCategory,
                        quantity,
                        foodInputExDate
                    )

                    if (message == "") {
                        scope.launch {
                            try {
                                // Move the photo from temporary cache to permanent app storage
                                val imagePath = if (foodPhoto != null) {
                                    withContext(Dispatchers.IO) {
                                        val source = File(context.cacheDir, "food_photo.jpg")
                                        val dir = File(context.filesDir, CameraHandler.IMAGE_FOLDER).apply { mkdirs() }
                                        val target = File(dir, "FOOD_${System.currentTimeMillis()}.jpg")
                                        source.copyTo(target, overwrite = true).absolutePath
                                    }
                                } else null

                                val foodItem = FoodItem(
                                    name = foodName.trim(),
                                    quantity = quantity.toInt(),
                                    expiryDate = foodInputExDate,
                                    category = foodSelectCategory,
                                    isDonatable = false,
                                    imagePath = imagePath
                                )

                                // Room must run on a background thread
                                withContext(Dispatchers.IO) {
                                    foodDao.insertFood(foodItem)
                                }

                                message = "Food information is saved!"
                                foodName = ""
                                foodSelectCategory = ""
                                quantity = ""
                                foodInputExDate = ""
                                foodPhoto = null

                            } catch (e: Exception) {
                                Log.e("RecordFood", "Save failed", e)
                                message = "Unable to save food information."
                            }
                        }
                    }
                },
                modifier = Modifier.fillMaxWidth(),
                colors = ButtonDefaults.buttonColors(
                    containerColor = sageGreen
                )
            ) {
                Text("Save Food")
            }
        }
    }
}

