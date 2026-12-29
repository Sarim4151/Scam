package com.hinnka.mycamera.ml

import android.content.Context
import android.net.Uri
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import java.net.HttpURLConnection
import java.net.URL
import java.util.zip.ZipInputStream

enum class CatalogModelCategory(val label: String) {
    DEPTH("Depth & 3D Normals"),
    DETECTION("Object, Segmentation & Scene"),
    RESTORATION("Super-Resolution & Restore"),
}

data class CatalogModelEntry(
    val id: String,
    val title: String,
    val subtitle: String,
    val category: CatalogModelCategory,
    val downloadUrl: String,
    val repoUrl: String,
    val builtInDepthModel: DepthModel.BuiltIn? = null,
    val badge: String? = null,
)

/**
 * Verified direct download catalog for LiteRT / TFLite models (built-in Hugging Face depth
 * models, MediaPipe detection/segmentation/scene models, and Qualcomm AI Hub models).
 */
object ModelCatalog {
    val entries = listOf(
        CatalogModelEntry(
            id = "depth_anything_v3_small_fp16",
            title = "Depth Anything V3 Small (GPU FP16, ~52 MB)",
            subtitle = "Best daily balance of sharp edges, 3D geometry & speed (SHA-256 verified)",
            category = CatalogModelCategory.DEPTH,
            downloadUrl = "https://huggingface.co/litert-community/Depth-Anything-3-Small/resolve/5cd25d936e3fde2edef68f53b4123401454ac9c8/da3_small_gpu_fp16.tflite",
            repoUrl = "https://huggingface.co/litert-community/Depth-Anything-3-Small",
            builtInDepthModel = DepthModel.DEPTH_ANYTHING_V3,
            badge = "★ BEST DAILY DEPTH",
        ),
        CatalogModelEntry(
            id = "apple_depth_pro_2_fp16",
            title = "Apple Depth Pro 2 (504×896 FP16, ~185 MB)",
            subtitle = "Highest still-photo edge detail (hair, foliage, glass). Research license; heavy on RAM",
            category = CatalogModelCategory.DEPTH,
            downloadUrl = "https://huggingface.co/Binjia/depth-pro-2-b-litert/resolve/e0b8153f70a8e5053fa39659abe8b868c347fb95/depth_pro_2_b_504x896_fp16_weights.tflite",
            repoUrl = "https://huggingface.co/apple/DepthPro2-B",
            builtInDepthModel = DepthModel.APPLE_DEPTH_PRO_2,
            badge = "★ BEST STILL EDGES",
        ),
        CatalogModelEntry(
            id = "metric3d_v2_fp16",
            title = "Metric3D v2 (FP16)",
            subtitle = "Real metric 3D depth & surface normals for physically accurate Studio Lighting",
            category = CatalogModelCategory.DEPTH,
            downloadUrl = "https://huggingface.co/mlboydaisuke/Metric3D-v2-LiteRT/resolve/main/metric3d_fp16.tflite",
            repoUrl = "https://huggingface.co/mlboydaisuke/Metric3D-v2-LiteRT",
            badge = "★ BEST FOR 3D NORMALS",
        ),
        CatalogModelEntry(
            id = "tipsv2_b14_dpt_fp16",
            title = "TIPSv2-B14 DPT Depth (FP16)",
            subtitle = "High-detail DPT monocular depth with sharp object boundaries",
            category = CatalogModelCategory.DEPTH,
            downloadUrl = "https://huggingface.co/litert-community/TIPSv2-B14-DPT-LiteRT/resolve/main/tipsv2_b14_dpt_erf_fp16.tflite",
            repoUrl = "https://huggingface.co/litert-community/TIPSv2-B14-DPT-LiteRT",
            badge = "★ SHARP DEPTH EDGES",
        ),
        CatalogModelEntry(
            id = "midas_small_256_fp16",
            title = "MiDaS Small 256 (FP16)",
            subtitle = "Ultra-lightweight fast depth fallback ideal for older or 4–6 GB RAM phones",
            category = CatalogModelCategory.DEPTH,
            downloadUrl = "https://huggingface.co/litert-community/MiDaS-small/resolve/main/midas_small_256_fp16.tflite",
            repoUrl = "https://huggingface.co/litert-community/MiDaS-small",
            badge = "★ BEST FOR LOW RAM",
        ),
        CatalogModelEntry(
            id = "depth_anything_v2_float",
            title = "Depth Anything V2 (Float TFLite)",
            subtitle = "High-accuracy monocular depth for Portrait Bokeh & Focus Zones",
            category = CatalogModelCategory.DEPTH,
            downloadUrl = "https://qaihub-public-assets.s3.us-west-2.amazonaws.com/qai-hub-models/models/depth_anything_v2/releases/v0.70.0/depth_anything_v2-tflite-float.zip",
            repoUrl = "https://huggingface.co/qualcomm/Depth-Anything-V2",
        ),
        CatalogModelEntry(
            id = "dis_isnet_litert",
            title = "DIS-ISNet (Dichotomous Object Seg)",
            subtitle = "Ultra-sharp general object segmentation (mugs, shoes, products, glass edges)",
            category = CatalogModelCategory.DETECTION,
            downloadUrl = "https://huggingface.co/litert-community/DIS-ISNet-LiteRT/resolve/main/dis.tflite",
            repoUrl = "https://huggingface.co/litert-community/DIS-ISNet-LiteRT",
            badge = "★ BEST FOR OBJECTS",
        ),
        CatalogModelEntry(
            id = "ormbg_litert",
            title = "ORMBG (Object Cutout & Matting)",
            subtitle = "High-accuracy foreground/background separation for Studio & product shots",
            category = CatalogModelCategory.DETECTION,
            downloadUrl = "https://huggingface.co/litert-community/ormbg-LiteRT/resolve/main/ormbg.tflite",
            repoUrl = "https://huggingface.co/litert-community/ormbg-LiteRT",
            badge = "★ BEST PRODUCT CUTOUT",
        ),
        CatalogModelEntry(
            id = "modnet_litert",
            title = "MODNet (Portrait & Hair Matting)",
            subtitle = "Smooth real-time portrait matte with fine hair transitions",
            category = CatalogModelCategory.DETECTION,
            downloadUrl = "https://huggingface.co/litert-community/MODNet-LiteRT/resolve/main/modnet.tflite",
            repoUrl = "https://huggingface.co/litert-community/MODNet-LiteRT",
            badge = "★ BEST PORTRAIT MATTING",
        ),
        CatalogModelEntry(
            id = "unisal_saliency_fp16",
            title = "UniSal Saliency (FP16)",
            subtitle = "Predicts the main focal object the human eye looks at for auto-lighting",
            category = CatalogModelCategory.DETECTION,
            downloadUrl = "https://huggingface.co/litert-community/UniSal-Saliency-LiteRT/resolve/main/unisal_fp16.tflite",
            repoUrl = "https://huggingface.co/litert-community/UniSal-Saliency-LiteRT",
            badge = "★ BEST AUTO SUBJECT",
        ),
        CatalogModelEntry(
            id = "mediapipe_hair_segmenter",
            title = "MediaPipe Hair Segmenter",
            subtitle = "Dedicated hair confidence mask for rim lighting & portrait bokeh",
            category = CatalogModelCategory.DETECTION,
            downloadUrl = "https://huggingface.co/litert-community/MediaPipe-ImageSegmenter-Hair/resolve/main/hair_segmenter.tflite",
            repoUrl = "https://huggingface.co/litert-community/MediaPipe-ImageSegmenter-Hair",
            badge = "★ BEST FOR HAIR",
        ),
        CatalogModelEntry(
            id = "mediapipe_magic_touch",
            title = "MediaPipe MagicTouch (Tap-to-Mask)",
            subtitle = "Interactive segmenter — isolate the exact object you tap",
            category = CatalogModelCategory.DETECTION,
            downloadUrl = "https://huggingface.co/litert-community/MediaPipe-InteractiveSegmenter-MagicTouch/resolve/main/interactive_segmentation.task",
            repoUrl = "https://huggingface.co/litert-community/MediaPipe-InteractiveSegmenter-MagicTouch",
            badge = "★ BEST TAP-TO-MASK",
        ),
        CatalogModelEntry(
            id = "mediapipe_edgetam_tracker",
            title = "MediaPipe EdgeTAM (Live Mask Tracker)",
            subtitle = "Tracks a selected object mask across moving frames (FP16)",
            category = CatalogModelCategory.DETECTION,
            downloadUrl = "https://huggingface.co/litert-community/MediaPipe-MaskTracker-EdgeTAM/resolve/main/edgetam_S1024_m2_fp16.task",
            repoUrl = "https://huggingface.co/litert-community/MediaPipe-MaskTracker-EdgeTAM",
            badge = "★ BEST LIVE TRACKING",
        ),
        CatalogModelEntry(
            id = "efficientdet_lite0_int8",
            title = "EfficientDet-Lite0 (Object Detection, INT8)",
            subtitle = "Fast multi-object detection (~4 MB) for people, pets, food, cars & objects",
            category = CatalogModelCategory.DETECTION,
            downloadUrl = "https://storage.googleapis.com/mediapipe-models/object_detector/efficientdet_lite0/int8/1/efficientdet_lite0.tflite",
            repoUrl = "https://ai.google.dev/edge/mediapipe/solutions/vision/object_detector",
            badge = "★ BEST FAST DETECTOR",
        ),
        CatalogModelEntry(
            id = "efficientdet_lite2_float",
            title = "EfficientDet-Lite2 (Object Detection, Float)",
            subtitle = "Higher-accuracy object detector (~19 MB) for detailed framing & lighting",
            category = CatalogModelCategory.DETECTION,
            downloadUrl = "https://storage.googleapis.com/mediapipe-models/object_detector/efficientdet_lite2/float32/1/efficientdet_lite2.tflite",
            repoUrl = "https://ai.google.dev/edge/mediapipe/solutions/vision/object_detector",
        ),
        CatalogModelEntry(
            id = "yolox_w8a8",
            title = "YOLOX (Object Detection, W8A8)",
            subtitle = "Qualcomm AI Hub quantized fast object detector",
            category = CatalogModelCategory.DETECTION,
            downloadUrl = "https://qaihub-public-assets.s3.us-west-2.amazonaws.com/qai-hub-models/models/yolox/releases/v0.70.0/yolox-tflite-w8a8.zip",
            repoUrl = "https://huggingface.co/qualcomm/YOLOX",
        ),
        CatalogModelEntry(
            id = "deeplab_v3_seg",
            title = "DeepLab v3 (21-Class Object Segmentation)",
            subtitle = "Segments people, pets, cars, furniture & foreground objects (~3 MB)",
            category = CatalogModelCategory.DETECTION,
            downloadUrl = "https://storage.googleapis.com/mediapipe-models/image_segmenter/deeplab_v3/float32/1/deeplab_v3.tflite",
            repoUrl = "https://ai.google.dev/edge/mediapipe/solutions/vision/image_segmenter",
        ),
        CatalogModelEntry(
            id = "selfie_multiclass_256",
            title = "Selfie Multiclass 256 (Person / Hair / Skin)",
            subtitle = "6-class portrait & skin segmentation mask (~16 MB)",
            category = CatalogModelCategory.DETECTION,
            downloadUrl = "https://storage.googleapis.com/mediapipe-models/image_segmenter/selfie_multiclass_256x256/float32/1/selfie_multiclass_256x256.tflite",
            repoUrl = "https://ai.google.dev/edge/mediapipe/solutions/vision/image_segmenter",
        ),
        CatalogModelEntry(
            id = "efficientnet_lite0_int8",
            title = "EfficientNet-Lite0 (Scene Classifier, INT8)",
            subtitle = "Fast 1,000-class object & scene recognizer (~5 MB)",
            category = CatalogModelCategory.DETECTION,
            downloadUrl = "https://storage.googleapis.com/mediapipe-models/image_classifier/efficientnet_lite0/int8/1/efficientnet_lite0.tflite",
            repoUrl = "https://ai.google.dev/edge/mediapipe/solutions/vision/image_classifier",
        ),
        CatalogModelEntry(
            id = "efficientnet_lite2_float",
            title = "EfficientNet-Lite2 (Scene Classifier, Float)",
            subtitle = "Higher-accuracy 1,000-class object & scene recognizer (~24 MB)",
            category = CatalogModelCategory.DETECTION,
            downloadUrl = "https://storage.googleapis.com/mediapipe-models/image_classifier/efficientnet_lite2/float32/1/efficientnet_lite2.tflite",
            repoUrl = "https://ai.google.dev/edge/mediapipe/solutions/vision/image_classifier",
        ),
        CatalogModelEntry(
            id = "mediapipe_face_landmarker",
            title = "MediaPipe Face Mesh (478 3D Landmarks)",
            subtitle = "Crisp real-time 3D wireframe mesh for portraits & Studio Lighting (~3.8 MB)",
            category = CatalogModelCategory.DETECTION,
            downloadUrl = "https://storage.googleapis.com/mediapipe-models/face_landmarker/face_landmarker/float16/1/face_landmarker.task",
            repoUrl = "https://ai.google.dev/edge/mediapipe/solutions/vision/face_landmarker",
            badge = "★ BEST FOR 3D FACE MESH",
        ),
        CatalogModelEntry(
            id = "mediapipe_hand_landmarker",
            title = "MediaPipe Hand Landmarker (21 3D Landmarks)",
            subtitle = "Real-time hand tracking & wireframe landmarks",
            category = CatalogModelCategory.DETECTION,
            downloadUrl = "https://huggingface.co/litert-community/MediaPipe-HandLandmarker-Full/resolve/main/hand_landmarker.task",
            repoUrl = "https://huggingface.co/litert-community/MediaPipe-HandLandmarker-Full",
            badge = "★ BEST FOR HANDS",
        ),
        CatalogModelEntry(
            id = "mediapipe_pose_landmarker_full",
            title = "MediaPipe Pose Landmarker (33 Body Landmarks)",
            subtitle = "Full-body 3D pose landmarks for framing & portrait coaching",
            category = CatalogModelCategory.DETECTION,
            downloadUrl = "https://huggingface.co/litert-community/MediaPipe-PoseLandmarker-Full/resolve/main/pose_landmarker_full.task",
            repoUrl = "https://huggingface.co/litert-community/MediaPipe-PoseLandmarker-Full",
            badge = "★ BEST BODY MESH",
        ),
        CatalogModelEntry(
            id = "mediapipe_gesture_recognizer",
            title = "MediaPipe Gesture Recognizer",
            subtitle = "Recognizes palm, peace & thumbs-up for hands-free shutter",
            category = CatalogModelCategory.DETECTION,
            downloadUrl = "https://huggingface.co/litert-community/MediaPipe-GestureRecognizer/resolve/main/gesture_recognizer.task",
            repoUrl = "https://huggingface.co/litert-community/MediaPipe-GestureRecognizer",
            badge = "★ BEST GESTURE SHUTTER",
        ),
        CatalogModelEntry(
            id = "mlsd_tiny_fp16",
            title = "M-LSD Tiny (Leading Lines & Horizon)",
            subtitle = "Fast geometric line-segment detector for composition & horizon guides",
            category = CatalogModelCategory.DETECTION,
            downloadUrl = "https://huggingface.co/litert-community/M-LSD-tiny-LiteRT/resolve/main/mlsd_fp16.tflite",
            repoUrl = "https://huggingface.co/litert-community/M-LSD-tiny-LiteRT",
            badge = "★ BEST LEADING LINES",
        ),
        CatalogModelEntry(
            id = "ppocrv6_small_det",
            title = "PP-OCRv6 Small (Text Detector)",
            subtitle = "Fast on-device text region detection for document scanning",
            category = CatalogModelCategory.DETECTION,
            downloadUrl = "https://huggingface.co/litert-community/PP-OCRv6-Small-LiteRT/resolve/main/ppocrv6_small_det_640_fp32.tflite",
            repoUrl = "https://huggingface.co/litert-community/PP-OCRv6-Small-LiteRT",
            badge = "★ BEST OCR SCANNER",
        ),
        CatalogModelEntry(
            id = "nafnet_sidd_width32_fp16",
            title = "NAFNet SIDD (AI Denoise, FP16)",
            subtitle = "Real-world low-light & high-ISO photo denoising model",
            category = CatalogModelCategory.RESTORATION,
            downloadUrl = "https://huggingface.co/litert-community/NAFNet-SIDD-width32-LiteRT/resolve/main/nafnet_sidd_width32_fp16.tflite",
            repoUrl = "https://huggingface.co/litert-community/NAFNet-SIDD-width32-LiteRT",
            badge = "★ BEST AI DENOISE",
        ),
        CatalogModelEntry(
            id = "nafnet_gopro_width32_fp16",
            title = "NAFNet GoPro (AI Motion Deblur, FP16)",
            subtitle = "Rescues shaky handheld & motion-blurred shots",
            category = CatalogModelCategory.RESTORATION,
            downloadUrl = "https://huggingface.co/litert-community/NAFNet-GoPro-width32-LiteRT/resolve/main/nafnet_fp16.tflite",
            repoUrl = "https://huggingface.co/litert-community/NAFNet-GoPro-width32-LiteRT",
            badge = "★ BEST MOTION DEBLUR",
        ),
        CatalogModelEntry(
            id = "gfpgan_v14_fp16",
            title = "GFPGAN v1.4 (AI Face Restoration, FP16)",
            subtitle = "Sharpens soft, noisy, or low-resolution portrait faces",
            category = CatalogModelCategory.RESTORATION,
            downloadUrl = "https://huggingface.co/litert-community/GFPGAN-v1.4-LiteRT/resolve/main/gfpgan_fp16.tflite",
            repoUrl = "https://huggingface.co/litert-community/GFPGAN-v1.4-LiteRT",
            badge = "★ BEST FACE RESTORE",
        ),
        CatalogModelEntry(
            id = "migan_512_places2_fp16",
            title = "MI-GAN 512 Places2 (Object Eraser, FP16)",
            subtitle = "On-device generative inpainting for removing unwanted objects/people",
            category = CatalogModelCategory.RESTORATION,
            downloadUrl = "https://huggingface.co/litert-community/MI-GAN-512-Places2-LiteRT/resolve/main/migan_fp16.tflite",
            repoUrl = "https://huggingface.co/litert-community/MI-GAN-512-Places2-LiteRT",
            badge = "★ BEST OBJECT ERASER",
        ),
        CatalogModelEntry(
            id = "zerodce_512_fp16",
            title = "Zero-DCE 512 (Neural Low-Light, FP16)",
            subtitle = "Zero-reference night & shadow curve enhancement",
            category = CatalogModelCategory.RESTORATION,
            downloadUrl = "https://huggingface.co/mlboydaisuke/zero-dce-litert/resolve/main/zerodce_512_fp16.tflite",
            repoUrl = "https://huggingface.co/mlboydaisuke/zero-dce-litert",
            badge = "★ BEST LOW-LIGHT AI",
        ),
        CatalogModelEntry(
            id = "dewarpnet_litert",
            title = "DewarpNet (Document Unwarp)",
            subtitle = "Flattens curved pages, receipts & perspective-skewed documents",
            category = CatalogModelCategory.RESTORATION,
            downloadUrl = "https://huggingface.co/litert-community/DewarpNet-LiteRT/resolve/main/dewarp.tflite",
            repoUrl = "https://huggingface.co/litert-community/DewarpNet-LiteRT",
            badge = "★ BEST DOC UNWARP",
        ),
        CatalogModelEntry(
            id = "realesrgan_general_x4v3_w8a8",
            title = "Real-ESRGAN General x4v3 (W8A8)",
            subtitle = "Fast quantized NPU/CPU 4x super-resolution & detail restoration",
            category = CatalogModelCategory.RESTORATION,
            downloadUrl = "https://qaihub-public-assets.s3.us-west-2.amazonaws.com/qai-hub-models/models/real_esrgan_general_x4v3/releases/v0.70.0/real_esrgan_general_x4v3-tflite-w8a8.zip",
            repoUrl = "https://huggingface.co/qualcomm/Real-ESRGAN-General-x4v3",
            badge = "★ BEST 4X SUPER-RES",
        ),
        CatalogModelEntry(
            id = "realesrgan_general_x4v3_float",
            title = "Real-ESRGAN General x4v3 (Float)",
            subtitle = "Full-precision 4x super-resolution for maximum fine texture",
            category = CatalogModelCategory.RESTORATION,
            downloadUrl = "https://qaihub-public-assets.s3.us-west-2.amazonaws.com/qai-hub-models/models/real_esrgan_general_x4v3/releases/v0.70.0/real_esrgan_general_x4v3-tflite-float.zip",
            repoUrl = "https://huggingface.co/qualcomm/Real-ESRGAN-General-x4v3",
        ),
        CatalogModelEntry(
            id = "realesrgan_x4plus_w8a8",
            title = "Real-ESRGAN x4plus (W8A8)",
            subtitle = "Fast quantized photo restoration & sharpening",
            category = CatalogModelCategory.RESTORATION,
            downloadUrl = "https://qaihub-public-assets.s3.us-west-2.amazonaws.com/qai-hub-models/models/real_esrgan_x4plus/releases/v0.70.0/real_esrgan_x4plus-tflite-w8a8.zip",
            repoUrl = "https://huggingface.co/qualcomm/Real-ESRGAN-x4plus",
        ),
        CatalogModelEntry(
            id = "realesrgan_x4plus_float",
            title = "Real-ESRGAN x4plus (Float)",
            subtitle = "Full-precision photo restoration & 4x upscaling",
            category = CatalogModelCategory.RESTORATION,
            downloadUrl = "https://qaihub-public-assets.s3.us-west-2.amazonaws.com/qai-hub-models/models/real_esrgan_x4plus/releases/v0.70.0/real_esrgan_x4plus-tflite-float.zip",
            repoUrl = "https://huggingface.co/qualcomm/Real-ESRGAN-x4plus",
        ),
        CatalogModelEntry(
            id = "quicksrnetlarge_float",
            title = "QuickSRNet Large (4x Fast SR)",
            subtitle = "Ultra-fast mobile super-resolution tuned for zoomed crops",
            category = CatalogModelCategory.RESTORATION,
            downloadUrl = "https://qaihub-public-assets.s3.us-west-2.amazonaws.com/qai-hub-models/models/quicksrnetlarge/releases/v0.70.0/quicksrnetlarge-tflite-float.zip",
            repoUrl = "https://huggingface.co/qualcomm/QuickSRNetLarge",
        ),
        CatalogModelEntry(
            id = "quicksrnetlarge_w8a8",
            title = "QuickSRNet Large (W8A8)",
            subtitle = "Fast quantized mobile 4x digital-zoom upscaler",
            category = CatalogModelCategory.RESTORATION,
            downloadUrl = "https://qaihub-public-assets.s3.us-west-2.amazonaws.com/qai-hub-models/models/quicksrnetlarge/releases/v0.70.0/quicksrnetlarge-tflite-w8a8.zip",
            repoUrl = "https://huggingface.co/qualcomm/QuickSRNetLarge",
        ),
        CatalogModelEntry(
            id = "sesr_m5_float",
            title = "SESR-M5 (Float Fast SR)",
            subtitle = "Sparsity-enforced mobile super-resolution for crisp low-power zoom detail",
            category = CatalogModelCategory.RESTORATION,
            downloadUrl = "https://qaihub-public-assets.s3.us-west-2.amazonaws.com/qai-hub-models/models/sesr_m5/releases/v0.50.2/sesr_m5-tflite-float.zip",
            repoUrl = "https://huggingface.co/qualcomm/SESR-M5",
        ),
        CatalogModelEntry(
            id = "sesr_m5_w8a8",
            title = "SESR-M5 (W8A8 Ultra-Fast)",
            subtitle = "Quantized NPU/CPU sparse super-resolution for rapid photo enhancement",
            category = CatalogModelCategory.RESTORATION,
            downloadUrl = "https://qaihub-public-assets.s3.us-west-2.amazonaws.com/qai-hub-models/models/sesr_m5/releases/v0.50.2/sesr_m5-tflite-w8a8.zip",
            repoUrl = "https://huggingface.co/qualcomm/SESR-M5",
        ),
        CatalogModelEntry(
            id = "pmrid_bayer_onnx",
            title = "PMRID Bayer RAW Denoise (ONNX, ~4 MB)",
            subtitle = "4-channel Bayer RAW denoiser — manual ONNX import from MegEngine/PMRID",
            category = CatalogModelCategory.RESTORATION,
            downloadUrl = "",
            repoUrl = "https://github.com/MegEngine/PMRID",
            badge = "MANUAL ONNX",
        ),
        CatalogModelEntry(
            id = "night_to_day_v3_onnx",
            title = "Night-to-Day Enhancement v3 (ONNX, ~7 MB)",
            subtitle = "256×256 tiled neural low-light enhancement — manual ONNX import from HuggingFace",
            category = CatalogModelCategory.RESTORATION,
            downloadUrl = "",
            repoUrl = "https://huggingface.co/tyakovenko/night-to-day-enhancement-model-v3",
            badge = "MANUAL ONNX",
        ),
        CatalogModelEntry(
            id = "night_to_day_v2_onnx",
            title = "Night-to-Day Enhancement v2 (ONNX, ~7 MB)",
            subtitle = "256×256 tiled low-light neural brightening — manual ONNX import from HuggingFace",
            category = CatalogModelCategory.RESTORATION,
            downloadUrl = "",
            repoUrl = "https://huggingface.co/tyakovenko/night-to-day-enhancement-model-v2",
            badge = "MANUAL ONNX",
        ),
        CatalogModelEntry(
            id = "rrdbnet_lowlight_4x_sr_onnx",
            title = "RRDBNet Low-Light 4× SR (ONNX, ~65 MB)",
            subtitle = "128×128 tiled 4× super-resolution — manual ONNX import from HuggingFace",
            category = CatalogModelCategory.RESTORATION,
            downloadUrl = "",
            repoUrl = "https://huggingface.co/TanishqSinghIITM/RRDBNET-LOWLIGHT-4x-SR",
            badge = "MANUAL ONNX",
        ),
        CatalogModelEntry(
            id = "unreflect_anything_cvpr2026",
            title = "UnReflectAnything (CVPR 2026)",
            subtitle = "RGB-only glass reflection removal — repo reference (weights not hosted directly)",
            category = CatalogModelCategory.RESTORATION,
            downloadUrl = "",
            repoUrl = "https://github.com/alberto-rota/UnReflectAnything",
            badge = "REPO ONLY",
        ),
        CatalogModelEntry(
            id = "unicac_aberration_cvpr2026",
            title = "UniCAC Aberration Correction (CVPR 2026)",
            subtitle = "Corner softness & chromatic aberration — repo reference (weights not hosted directly)",
            category = CatalogModelCategory.RESTORATION,
            downloadUrl = "",
            repoUrl = "https://github.com/XiaolongQian/UniCAC",
            badge = "REPO ONLY",
        ),
        CatalogModelEntry(
            id = "mobile_spectral_cc_cvpr2026",
            title = "Mobile Spectral Color Correction (CVPR 2026)",
            subtitle = "Mixed-lighting color correction — repo reference (weights not hosted directly)",
            category = CatalogModelCategory.RESTORATION,
            downloadUrl = "",
            repoUrl = "https://github.com/LucaCogo/Mobile-Spectral-CC",
            badge = "REPO ONLY",
        ),
    )

    private fun modelExt(entry: CatalogModelEntry): String = when {
        entry.downloadUrl.endsWith(".task", ignoreCase = true) -> "task"
        entry.id.endsWith("_onnx", ignoreCase = true) -> "onnx"
        else -> "tflite"
    }

    fun modelFile(context: Context, entry: CatalogModelEntry): File {
        val dir = when {
            entry.id.endsWith("_onnx", ignoreCase = true) -> OnnxEnhancementRunner.modelsDir(context)
            entry.category == CatalogModelCategory.DETECTION -> File(context.filesDir, "ml_detection_models")
            else -> File(context.filesDir, "ml_catalog_downloads")
        }
        val primary = File(dir, "${entry.id}.${modelExt(entry)}")
        if (primary.exists() && primary.length() > 1024L) return primary
        // Compatibility fallback if an older download saved .task under .tflite
        val fallback = File(dir, "${entry.id}.tflite")
        return if (fallback.exists() && fallback.length() > 1024L) fallback else primary
    }

    fun isInstalled(context: Context, entry: CatalogModelEntry): Boolean {
        entry.builtInDepthModel?.let { builtIn ->
            return DepthModelManager.isInstalled(context, builtIn)
        }
        if (entry.id == "selfie_multiclass_256" && SelfieMulticlassSegmenter.isAvailable(context)) {
            return true
        }
        if (entry.id == "pmrid_bayer_onnx" && OnnxEnhancementRunner.isModelAvailable(context, "pmrid_bayer.onnx")) {
            return true
        }
        return modelFile(context, entry).let { it.exists() && it.length() > 1024L }
    }

    fun installedSizeBytes(context: Context, entry: CatalogModelEntry): Long {
        entry.builtInDepthModel?.let { builtIn ->
            return DepthModelManager.installedModelFileOrNull(context, builtIn)?.length() ?: 0L
        }
        return modelFile(context, entry).takeIf { it.exists() }?.length() ?: 0L
    }

    suspend fun deleteEntry(
        context: Context,
        entry: CatalogModelEntry,
        restorationRunner: TiledRestorationModelRunner? = null,
    ): Result<String> = withContext(Dispatchers.IO) {
        runCatching {
            entry.builtInDepthModel?.let { builtIn ->
                DepthModelManager.deleteBuiltInModel(context, builtIn)
                return@runCatching entry.title
            }
            val dir = when (entry.category) {
                CatalogModelCategory.DETECTION -> File(context.filesDir, "ml_detection_models")
                else -> File(context.filesDir, "ml_catalog_downloads")
            }
            val tflite = File(dir, "${entry.id}.tflite")
            val task = File(dir, "${entry.id}.task")
            val zip = File(dir, "${entry.id}.zip")
            if (entry.category == CatalogModelCategory.DETECTION) {
                TfliteVisionModelRunner.invalidate(entry.id)
                MediaPipeTasksRunner.invalidate(entry.id)
                if (entry.id == MediaPipeFaceMeshEngine.MODEL_ID) {
                    MediaPipeFaceMeshEngine.invalidate()
                }
            }
            if (entry.category == CatalogModelCategory.RESTORATION) {
                SpecializedImageRestoreRunner.invalidate(entry.id)
                val active = restorationRunner?.modelName
                if (active != null && (active == entry.title || active == tflite.name)) {
                    restorationRunner.close()
                }
            }
            if (tflite.exists()) tflite.delete()
            if (task.exists()) task.delete()
            if (zip.exists()) zip.delete()
            val onnx = File(OnnxEnhancementRunner.modelsDir(context), "${entry.id}.onnx")
            if (onnx.exists()) {
                OnnxEnhancementRunner.invalidate(onnx.name)
                onnx.delete()
            }
            entry.title
        }
    }

    suspend fun downloadAndExtractTflite(
        context: Context,
        entry: CatalogModelEntry,
        onProgress: (Float) -> Unit,
    ): Result<File> = withContext(Dispatchers.IO) {
        runCatching {
            if (entry.downloadUrl.isBlank()) {
                error("Manual import required — visit ${entry.repoUrl} to obtain model weights.")
            }
            val dir = when {
                entry.id.endsWith("_onnx", ignoreCase = true) -> OnnxEnhancementRunner.modelsDir(context).apply { mkdirs() }
                entry.category == CatalogModelCategory.DETECTION -> File(context.filesDir, "ml_detection_models").apply { mkdirs() }
                else -> File(context.filesDir, "ml_catalog_downloads").apply { mkdirs() }
            }
            val cleanUrl = entry.downloadUrl.substringBefore('?')
            val isDirectTask = cleanUrl.endsWith(".task", ignoreCase = true)
            val isDirectTflite = cleanUrl.endsWith(".tflite", ignoreCase = true)
            val targetFile = when {
                isDirectTask -> File(dir, "${entry.id}.task")
                isDirectTflite -> File(dir, "${entry.id}.tflite")
                else -> File(dir, "${entry.id}.zip")
            }
            val partFile = File(dir, "${targetFile.name}.part")
            var lastError: Throwable? = null
            var downloadedOk = false
            for (attempt in 1..2) {
                var conn: HttpURLConnection? = null
                try {
                    var currentUrl = entry.downloadUrl
                    var hops = 0
                    while (true) {
                        conn?.disconnect()
                        conn = (URL(currentUrl).openConnection() as HttpURLConnection).apply {
                            connectTimeout = 25_000
                            readTimeout = 60_000
                            instanceFollowRedirects = false
                            setRequestProperty("User-Agent", "Mozilla/5.0 (Linux; Android 14) ScamCamera/1.0")
                            setRequestProperty("Accept", "*/*")
                        }
                        conn.connect()
                        val code = conn.responseCode
                        if (code in listOf(301, 302, 303, 307, 308)) {
                            val loc = conn.getHeaderField("Location")
                                ?: error("HTTP $code redirect missing Location for ${entry.title}")
                            if (++hops > 6) error("Too many redirects downloading ${entry.title}")
                            currentUrl = URL(URL(currentUrl), loc).toString()
                            continue
                        }
                        if (code !in 200..299) {
                            error("HTTP $code downloading ${entry.title}")
                        }
                        break
                    }
                    val activeConn = conn!!
                    val contentType = activeConn.contentType.orEmpty().lowercase()
                    if (contentType.contains("text/html")) {
                        error("${entry.title} returned an HTML page instead of a model file.")
                    }
                    val totalBytes = activeConn.contentLengthLong
                    activeConn.inputStream.use { input ->
                        FileOutputStream(partFile).use { out ->
                            val buf = ByteArray(64 * 1024)
                            var downloaded = 0L
                            while (true) {
                                kotlinx.coroutines.currentCoroutineContext().let { ctx ->
                                    if (!ctx[kotlinx.coroutines.Job]?.isActive.let { it == null || it }) {
                                        throw kotlinx.coroutines.CancellationException("Download cancelled")
                                    }
                                }
                                val n = input.read(buf)
                                if (n <= 0) break
                                out.write(buf, 0, n)
                                downloaded += n
                                if (totalBytes > 0) {
                                    onProgress((downloaded.toFloat() / totalBytes).coerceIn(0f, if (isDirectTflite || isDirectTask) 0.99f else 0.95f))
                                }
                            }
                        }
                    }
                    if (!partFile.renameTo(targetFile)) {
                        partFile.copyTo(targetFile, overwrite = true)
                        partFile.delete()
                    }
                    downloadedOk = true
                    break
                } catch (e: kotlinx.coroutines.CancellationException) {
                    partFile.delete()
                    throw e
                } catch (e: Exception) {
                    lastError = e
                    partFile.delete()
                    if (attempt < 2) {
                        kotlinx.coroutines.delay(800L)
                    }
                } finally {
                    conn?.disconnect()
                }
            }
            if (!downloadedOk) throw (lastError ?: IllegalStateException("Download failed for ${entry.title}"))

            if (isDirectTflite || isDirectTask) {
                if (!targetFile.exists() || targetFile.length() <= 1024L) {
                    targetFile.delete()
                    error("Downloaded model file is empty or corrupt: ${entry.title}")
                }
                onProgress(1f)
                return@runCatching targetFile
            }

            var extractedTflite: File? = null
            try {
                ZipInputStream(targetFile.inputStream().buffered()).use { zis ->
                    while (true) {
                        val ze = zis.nextEntry ?: break
                        if (!ze.isDirectory && ze.name.endsWith(".tflite", ignoreCase = true)) {
                            val outFile = File(dir, "${entry.id}.tflite")
                            try {
                                FileOutputStream(outFile).use { fos ->
                                    zis.copyTo(fos, bufferSize = 64 * 1024)
                                }
                                if (outFile.length() <= 1024L) {
                                    outFile.delete()
                                    error("Extracted model file is empty or corrupt: ${ze.name}")
                                }
                                extractedTflite = outFile
                            } catch (t: Throwable) {
                                outFile.delete()
                                throw t
                            }
                            break
                        }
                    }
                }
            } finally {
                targetFile.delete()
            }
            onProgress(1f)
            extractedTflite ?: error("No .tflite file found in archive")
        }
    }

    suspend fun installEntry(
        context: Context,
        entry: CatalogModelEntry,
        restorationRunner: TiledRestorationModelRunner?,
        onProgress: (Float) -> Unit,
    ): Result<String> {
        if (entry.builtInDepthModel != null) {
            return Result.failure(
                IllegalStateException("Built-in depth models must be downloaded via DepthModelManager")
            )
        }
        val fileRes = downloadAndExtractTflite(context, entry, onProgress)
        val tfliteFile = fileRes.getOrElse { return Result.failure(it) }
        return runCatching {
            when (entry.category) {
                CatalogModelCategory.DEPTH -> {
                    val imported = DepthModelManager.importModel(
                        context = context,
                        uri = Uri.fromFile(tfliteFile),
                        outputType = DepthOutputType.INVERSE_DEPTH,
                    )
                    imported.displayName
                }
                CatalogModelCategory.DETECTION -> {
                    TfliteVisionModelRunner.invalidate(entry.id)
                    MediaPipeTasksRunner.invalidate(entry.id)
                    if (entry.id == MediaPipeFaceMeshEngine.MODEL_ID) {
                        MediaPipeFaceMeshEngine.invalidate()
                    }
                    entry.title
                }
                CatalogModelCategory.RESTORATION -> {
                    val specializedIds = setOf(
                        SpecializedImageRestoreRunner.ID_NAFNET_DENOISE,
                        SpecializedImageRestoreRunner.ID_NAFNET_DEBLUR,
                        SpecializedImageRestoreRunner.ID_GFPGAN_FACE,
                        SpecializedImageRestoreRunner.ID_ZERO_DCE,
                        SpecializedImageRestoreRunner.ID_DEWARPNET,
                        SpecializedImageRestoreRunner.ID_MIGAN_INPAINT,
                    )
                    if (entry.id in specializedIds) {
                        SpecializedImageRestoreRunner.invalidate(entry.id)
                    } else {
                        restorationRunner?.loadFromFile(tfliteFile, entry.title)
                    }
                    entry.title
                }
            }
        }
    }
}
