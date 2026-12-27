package com.example.core.character

import kotlin.math.max
import kotlin.math.sqrt

data class Vec3(val x: Float, val y: Float, val z: Float)

data class MeshFace(val indices: IntArray)

data class ParsedMesh3D(
    val name: String,
    val isCalibrationRig: Boolean,
    val vertices: List<Vec3>,
    val faces: List<MeshFace>,
) {
    val vertexCount: Int get() = vertices.size
    val faceCount: Int get() = faces.size
}

/**
 * Real Wavefront OBJ mesh parser plus a clearly labeled reference material calibration rig
 * for previewing imported textures without pretending it is a proprietary Def Jam character mesh.
 */
object ObjMeshParser {

    fun parseObj(text: String, name: String = "mesh.obj"): Result<ParsedMesh3D> = runCatching {
        val rawVertices = mutableListOf<Vec3>()
        val faces = mutableListOf<MeshFace>()

        for (line in text.lineSequence()) {
            val trimmed = line.trim()
            if (trimmed.isEmpty() || trimmed.startsWith("#")) continue
            when {
                trimmed.startsWith("v ") -> {
                    val parts = trimmed.split(Regex("\\s+"))
                    if (parts.size >= 4) {
                        val x = parts[1].toFloatOrNull() ?: continue
                        val y = parts[2].toFloatOrNull() ?: continue
                        val z = parts[3].toFloatOrNull() ?: continue
                        rawVertices.add(Vec3(x, y, z))
                    }
                }
                trimmed.startsWith("f ") -> {
                    val parts = trimmed.split(Regex("\\s+")).drop(1)
                    if (parts.size >= 3) {
                        val idxs = parts.mapNotNull { token ->
                            val rawIdx = token.substringBefore('/').toIntOrNull() ?: return@mapNotNull null
                            val resolved = if (rawIdx < 0) rawVertices.size + rawIdx else rawIdx - 1
                            if (resolved in rawVertices.indices) resolved else null
                        }.toIntArray()
                        if (idxs.size >= 3) faces.add(MeshFace(idxs))
                    }
                }
            }
            if (rawVertices.size > 12_000 || faces.size > 16_000) {
                break // Safety cap for smooth software rendering on Galaxy A51
            }
        }

        require(rawVertices.isNotEmpty() && faces.isNotEmpty()) {
            "El archivo OBJ no contiene vértices ('v') y caras ('f') válidos."
        }

        // Normalize to centered unit sphere for clean camera orbiting
        var minX = Float.POSITIVE_INFINITY
        var maxX = Float.NEGATIVE_INFINITY
        var minY = Float.POSITIVE_INFINITY
        var maxY = Float.NEGATIVE_INFINITY
        var minZ = Float.POSITIVE_INFINITY
        var maxZ = Float.NEGATIVE_INFINITY
        for (v in rawVertices) {
            if (v.x < minX) minX = v.x
            if (v.x > maxX) maxX = v.x
            if (v.y < minY) minY = v.y
            if (v.y > maxY) maxY = v.y
            if (v.z < minZ) minZ = v.z
            if (v.z > maxZ) maxZ = v.z
        }
        val cx = (minX + maxX) / 2f
        val cy = (minY + maxY) / 2f
        val cz = (minZ + maxZ) / 2f
        val scale = max(max(maxX - minX, maxY - minY), maxZ - minZ).coerceAtLeast(0.0001f) / 1.8f

        val normalized = rawVertices.map { v ->
            Vec3((v.x - cx) / scale, (v.y - cy) / scale, (v.z - cz) / scale)
        }

        ParsedMesh3D(
            name = name,
            isCalibrationRig = false,
            vertices = normalized,
            faces = faces,
        )
    }

    /**
     * Explicit reference geometry used ONLY to preview lighting, camera controls,
     * and imported Face/Body/Clothing texture color calibration.
     */
    fun createMaterialCalibrationRig(): ParsedMesh3D {
        // Low-poly mannequin bust prism (head + torso + shoulders) clearly marked as calibration rig
        val verts = mutableListOf<Vec3>()
        val faces = mutableListOf<MeshFace>()

        fun addBox(cx: Float, cy: Float, cz: Float, hw: Float, hh: Float, hd: Float) {
            val b = verts.size
            verts.add(Vec3(cx - hw, cy - hh, cz - hd)) // 0
            verts.add(Vec3(cx + hw, cy - hh, cz - hd)) // 1
            verts.add(Vec3(cx + hw, cy + hh, cz - hd)) // 2
            verts.add(Vec3(cx - hw, cy + hh, cz - hd)) // 3
            verts.add(Vec3(cx - hw, cy - hh, cz + hd)) // 4
            verts.add(Vec3(cx + hw, cy - hh, cz + hd)) // 5
            verts.add(Vec3(cx + hw, cy + hh, cz + hd)) // 6
            verts.add(Vec3(cx - hw, cy + hh, cz + hd)) // 7

            faces.add(MeshFace(intArrayOf(b + 4, b + 5, b + 6, b + 7))) // front
            faces.add(MeshFace(intArrayOf(b + 1, b + 0, b + 3, b + 2))) // back
            faces.add(MeshFace(intArrayOf(b + 0, b + 4, b + 7, b + 3))) // left
            faces.add(MeshFace(intArrayOf(b + 5, b + 1, b + 2, b + 6))) // right
            faces.add(MeshFace(intArrayOf(b + 3, b + 7, b + 6, b + 2))) // top
            faces.add(MeshFace(intArrayOf(b + 0, b + 1, b + 5, b + 4))) // bottom
        }

        // Head
        addBox(0f, 0.72f, 0f, 0.22f, 0.24f, 0.22f)
        // Torso
        addBox(0f, 0.08f, 0f, 0.34f, 0.38f, 0.20f)
        // Left & right arms
        addBox(-0.48f, 0.04f, 0f, 0.11f, 0.36f, 0.12f)
        addBox(0.48f, 0.04f, 0f, 0.11f, 0.36f, 0.12f)
        // Legs base
        addBox(-0.17f, -0.60f, 0f, 0.13f, 0.30f, 0.14f)
        addBox(0.17f, -0.60f, 0f, 0.13f, 0.30f, 0.14f)

        return ParsedMesh3D(
            name = "Rig de calibración (sin malla Def Jam)",
            isCalibrationRig = true,
            vertices = verts,
            faces = faces,
        )
    }

    fun computeFaceNormal(a: Vec3, b: Vec3, c: Vec3): Vec3 {
        val ux = b.x - a.x
        val uy = b.y - a.y
        val uz = b.z - a.z
        val vx = c.x - a.x
        val vy = c.y - a.y
        val vz = c.z - a.z
        val nx = uy * vz - uz * vy
        val ny = uz * vx - ux * vz
        val nz = ux * vy - uy * vx
        val len = sqrt(nx * nx + ny * ny + nz * nz).coerceAtLeast(1e-6f)
        return Vec3(nx / len, ny / len, nz / len)
    }
}
