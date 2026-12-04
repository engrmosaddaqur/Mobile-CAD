plugins {
    alias(libs.plugins.kotlin.jvm)
    application
}

java {
    toolchain {
        languageVersion.set(JavaLanguageVersion.of(21))
    }
}

application {
    mainClass.set("com.example.desktop.MobileCadWindowsAppKt")
    applicationName = "Mobile CAD"
}

sourceSets {
    main {
        kotlin {
            srcDir("src/main/kotlin")
            srcDir("../app/src/main/java")
            include(
                "com/example/desktop/**",
                "com/example/cad/model/**",
                "com/example/cad/geometry/**",
                "com/example/cad/render/PreviewGeometry.kt",
                "com/example/cad/io/DxfParser.kt",
                "com/example/cad/io/DxfWriter.kt",
                "com/example/cad/io/DwgBinaryDecoder.kt",
                "com/example/cad/io/DwgBinaryEncoder.kt",
                "com/example/cad/io/DwgReedSolomon.kt",
                "com/example/cad/io/DwgEngine.kt",
                "com/example/cad/io/CadExportConfig.kt",
                "com/example/cad/io/CadVectorExporter.kt",
                "com/example/cad/io/CadMasterCodec.kt",
                "com/example/cad/io/SampleDrawings.kt",
                "com/example/cad/engine/UndoRedoManager.kt",
                "com/example/cad/engine/LayerManagerService.kt",
                "com/example/cad/engine/CommandProcessor.kt",
                "com/example/cad/engine/ToolModels.kt",
                "com/example/cad/engine/CadDimensioningEngine.kt",
                "com/example/cad/engine/CadToolExecutor.kt"
            )
        }
    }
}

tasks.jar {
    archiveFileName.set("cad-master-desktop.jar")
    manifest {
        attributes["Main-Class"] = "com.example.desktop.MobileCadWindowsAppKt"
    }
}

dependencies {
    testImplementation(libs.junit)
}
