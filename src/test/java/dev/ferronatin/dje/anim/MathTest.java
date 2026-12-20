package dev.ferronatin.dje.anim;

import dev.ferronatin.dje.display.Pose;
import dev.ferronatin.dje.display.Transforms;
import org.joml.Matrix4f;
import org.joml.Vector3f;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class MathTest {

    private static void near(float expected, float actual) {
        assertEquals(expected, actual, 1e-4f);
    }

    @Test
    void easingsStartAtZeroAndEndAtOne() {
        for (Easing e : Easing.values()) {
            if (e != Easing.STEP) assertEquals(0, e.apply(0), 1e-9, e.name());
            assertEquals(1, e.apply(1), 1e-9, e.name());
        }
        assertEquals(0.5, Easing.LINEAR.apply(0.5), 1e-9);
        assertTrue(Easing.EASE_IN.apply(0.5) < 0.5);
        assertTrue(Easing.EASE_OUT.apply(0.5) > 0.5);
    }

    @Test
    void poseRotatesAroundPivot() {
        // gira 90° em X na aresta (y=0, z=1): o topo do bloco (0,1,1) vai para (0,0,2)
        Pose p = Pose.identity().pivot(0, 0, 1).rotateX((float) (Math.PI / 2));
        Vector3f top = p.toMatrix().transformPosition(new Vector3f(0, 1, 1));
        near(0, top.x);
        near(0, top.y);
        near(2, top.z);
        // o pivô fica parado
        Vector3f pivot = p.toMatrix().transformPosition(new Vector3f(0, 0, 1));
        near(1, pivot.z);
        near(0, pivot.y);
    }

    @Test
    void poseLerpHalfway() {
        Pose a = Pose.identity();
        Pose b = Pose.identity().translate(4, 0, 0).rotateY((float) Math.PI / 2);
        Pose mid = Pose.lerp(a, b, 0.5f);
        near(2, mid.translation().x);
        // metade de 90° = 45°
        Vector3f x = mid.rotation().transform(new Vector3f(1, 0, 0));
        near((float) Math.cos(Math.PI / 4), x.x);
    }

    @Test
    void segmentGoesFromAToB() {
        Vector3f a = new Vector3f(1, 2, 3), b = new Vector3f(4, 6, 3);
        Matrix4f m = Transforms.segment(a, b, 0.2f);
        // centro da base do bloco (0.5, 0, 0.5) -> a; centro do topo (0.5, 1, 0.5) -> b
        Vector3f base = m.transformPosition(new Vector3f(0.5f, 0, 0.5f));
        Vector3f top = m.transformPosition(new Vector3f(0.5f, 1, 0.5f));
        assertTrue(base.distance(a) < 1e-4f, base.toString());
        assertTrue(top.distance(b) < 1e-4f, top.toString());
    }

    @Test
    void pixelUnitCoversOneBlock() {
        Matrix4f m = Transforms.pixelUnit();
        // fundo do text display " ": x de -0.05 até 0.075, y de 0 até 0.25
        Vector3f min = m.transformPosition(new Vector3f(-0.05f, 0, 0));
        Vector3f max = m.transformPosition(new Vector3f(0.075f, 0.25f, 0));
        near(0, min.x);
        near(0, min.y);
        near(1, max.x);
        near(1, max.y);
    }

    @Test
    void fastDecomposeMatchesMatrix() {
        java.util.Random rnd = new java.util.Random(7);
        for (int i = 0; i < 200; i++) {
            Matrix4f m = new Matrix4f().translate(rnd.nextFloat() * 4, rnd.nextFloat() * 4, rnd.nextFloat() * 4)
                    .rotateZ(rnd.nextFloat() * 6).rotateY(rnd.nextFloat() * 6).rotateX(rnd.nextFloat() * 6)
                    .scale(0.1f + rnd.nextFloat() * 3, 0.1f + rnd.nextFloat() * 3, i % 5 == 0 ? -0.5f : 0.1f + rnd.nextFloat() * 3);
            org.bukkit.util.Transformation t = Transforms.decompose(m);
            assertNotNull(t);
            Matrix4f back = new Matrix4f().translate(t.getTranslation()).rotate(t.getLeftRotation()).scale(t.getScale()).rotate(t.getRightRotation());
            Vector3f p = new Vector3f(rnd.nextFloat(), rnd.nextFloat(), rnd.nextFloat());
            assertTrue(m.transformPosition(new Vector3f(p)).distance(back.transformPosition(new Vector3f(p))) < 1e-3f, "i=" + i);
        }
        // cisalhamento: não dá para separar, usa o caminho do jogo
        Matrix4f shear = new Matrix4f(1, 0, 0, 0, 0.5f, 1, 0, 0, 0, 0, 1, 0, 0, 0, 0, 1);
        assertNull(Transforms.decompose(shear));
    }
}
