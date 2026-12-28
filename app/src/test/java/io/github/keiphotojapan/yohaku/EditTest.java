package io.github.keiphotojapan.yohaku;

import static org.junit.Assert.*;
import org.junit.Test;

public class EditTest {
    private static final float EPS=0.001f;
    private static final float[] IDENTITY={1,0,0,0,0, 0,1,0,0,0, 0,0,1,0,0, 0,0,0,1,0};

    @Test public void geometryOnlySkipsColorFiltering(){
        Edit e=new Edit();
        e.rotate();
        e.mirror();
        e.ratio=3;
        assertFalse(e.hasColorChanges());
        e.look=2;
        assertTrue(e.hasColorChanges());
        e.amount=0;
        assertFalse(e.hasColorChanges());
        e.values[Edit.WARMTH]=1;
        assertTrue(e.hasColorChanges());
    }
    @Test public void neutralColorIsIdentity(){
        assertArrayEquals(IDENTITY,new Edit().matrix(),EPS);
    }
    @Test public void zeroIntensityDoesNotApplyLook(){
        Edit e=new Edit();
        e.amount=0;
        for(int i=0;i<Edit.LOOKS.length;i++) {
            e.look=i;
            assertArrayEquals(IDENTITY,e.matrix(),EPS);
        }
    }
    @Test public void monochromeProducesEqualChannels(){
        Edit e=new Edit();
        e.look=4;
        float[] m=e.matrix();
        for(int i=0;i<5;i++){
            assertEquals(m[i],m[i+5],EPS);
            assertEquals(m[i],m[i+10],EPS);
        }
    }
    @Test public void undoSnapshotIsIndependent(){
        Edit first=new Edit();
        Edit changed=new Edit(first);
        changed.values[Edit.CONTRAST]=90;
        changed.mirror();
        assertEquals(0, first.values[Edit.CONTRAST]);
        assertFalse(first.flip);
        assertFalse(first.same(changed));
    }
    @Test public void fullResolutionAndSquareCrop(){
        Edit e=new Edit();
        assertArrayEquals(new float[]{0,0,7008,4672},e.crop(7008,4672),EPS);
        e.ratio=1;
        assertArrayEquals(new float[]{1168,0,4672,4672},e.crop(7008,4672),EPS);
    }
    @Test public void extremePansAreBounded(){
        Edit e=new Edit();
        for(int i=0;i<Edit.RATIOS.length;i++){
            e.ratio=i;
            e.x=-10;
            e.y=12;
            e.zoom=3;
            e.constrain(4000,3000);
            float[] r=e.crop(4000,3000);
            assertEquals(0,r[0],EPS);
            assertEquals(3000,r[1]+r[3],EPS);
            assertTrue(r[2]>0 && r[3]>0);
        }
    }
    @Test public void fourRotationsAndTwoMirrorsRestoreCenter(){
        Edit e=new Edit();
        e.zoom=2; e.x=.25f;e.y=.75f;
        Edit original=new Edit(e);
        for(int i=0;i<4;i++) e.rotate();
        e.mirror();e.mirror();
        assertTrue(original.same(e));
    }
    @Test public void exposureDoesNotAlterOpacity(){
        Edit e=new Edit();
        e.values[Edit.EXPOSURE]=50;
        float[] m=e.matrix();
        assertEquals(Math.sqrt(2),m[0],EPS);
        assertEquals(1,m[18],EPS);
        assertEquals(0,m[19],EPS);
    }

    @Test public void fiftyDistinctLearnedLooks(){
        assertEquals(51,Edit.LOOKS.length);
        assertEquals(51,Edit.PRESETS.length);
        java.util.Set<String> names=new java.util.HashSet<>(), matrices=new java.util.HashSet<>();
        Edit e=new Edit();
        for(int i=0;i<=50;i++){
            e.look=i;
            assertTrue(names.add(Edit.LOOKS[i]));
            assertTrue(matrices.add(java.util.Arrays.toString(e.matrix())));
        }
    }

    @Test public void extendedEditsAndBorderCanBeUndone(){
        Edit original=new Edit();
        assertEquals(81,original.values.length);
        Edit changed=new Edit(original);
        changed.border=50; changed.margin=6; changed.signature="Studio";
        changed.values[80]=68;
        assertTrue(changed.extended());
        assertFalse(changed.same(original));
        assertTrue(changed.same(new Edit(changed)));
        assertFalse(original.extended());
        assertEquals("",original.signature);
    }
}
