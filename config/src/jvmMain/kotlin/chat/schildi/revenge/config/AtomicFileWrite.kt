package chat.schildi.revenge.config

import java.io.File
import java.nio.file.Files
import java.nio.file.StandardCopyOption

fun File.writeTextAtomically(text: String) {
    val target = absoluteFile.toPath()
    Files.createDirectories(target.parent)
    val temp = Files.createTempFile(target.parent, "$name.", ".tmp")
    try {
        temp.toFile().writeText(text)
        Files.move(temp, target, StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE)
    } finally {
        Files.deleteIfExists(temp)
    }
}
