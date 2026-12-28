package me.tinyoverflow.buildbook.preview;

import static org.junit.jupiter.api.Assertions.assertEquals;

import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import java.nio.ByteBuffer;
import org.junit.jupiter.api.Test;

class GhostMeshTest {
    /** The format for creatures has more in it, like the one of Iris. */
    @Test
    void whatDoesNotBelongThereIsTakenOut() {
        var large = DefaultVertexFormat.ENTITY;
        var small = DefaultVertexFormat.BLOCK;
        var bytes = ByteBuffer.allocate(3 * large.getVertexSize());
        for (int i = 0; i < 3; i++) {
            for (int at = 0; at < large.getVertexSize(); at++) bytes.put(i * large.getVertexSize() + at, (byte) -1);
            for (var it : small.getElements()) bytes.putInt(i * large.getVertexSize() + large.getElement(it.name()).offset(), 100 * i + it.offset());
        }
        var plain = GhostMesh.plain(bytes, large, 3);
        assertEquals(3 * small.getVertexSize(), plain.remaining());
        for (int i = 0; i < 3; i++) for (var it : small.getElements()) assertEquals(100 * i + it.offset(), plain.getInt(i * small.getVertexSize() + it.offset()));
    }
}
