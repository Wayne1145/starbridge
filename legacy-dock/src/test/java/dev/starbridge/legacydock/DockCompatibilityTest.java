package dev.starbridge.legacydock;

import io.netty.buffer.ByteBuf;
import io.netty.buffer.Unpooled;
import java.io.InputStream;
import java.nio.file.Paths;
import java.util.Arrays;
import java.util.jar.JarFile;
import org.objectweb.asm.*;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.MethodNode;
import org.objectweb.asm.tree.analysis.Analyzer;
import org.objectweb.asm.tree.analysis.BasicInterpreter;

/** Run against the pinned original game mod. Exercise complete byte streams with multiple hulls and boundaries. */
public final class DockCompatibilityTest {
    /** Answers like the original for the Moon and the Earth only. */
    public static final class Moons {
        public boolean areDimensionsInSamePlanetMoonSystem(int target,int from) {return target==-28&&from==0;}
    }
    private static void require(boolean value,String reason) { if(!value) throw new AssertionError(reason); }
    private static void checkOriginalClass(JarFile ar,String className) throws Exception {
        String name=className.replace('.','/')+".class";
        byte[] original;
        try (InputStream in=ar.getInputStream(ar.getJarEntry(name))) {original=bytes(in);}
        byte[] changed=new DockTransformer().transform(className,className,original);
        require(!Arrays.equals(original,changed),className+" was unchanged");
        final int[] calls=new int[10];
        ClassNode whole=new ClassNode();
        new ClassReader(changed).accept(whole,0);
        for(Object method:whole.methods) new Analyzer(new BasicInterpreter()).analyze(whole.name,(MethodNode)method);
        new ClassReader(changed).accept(new ClassVisitor(Opcodes.ASM5) {
            @Override public MethodVisitor visitMethod(int a,String n,String d,String s,String[] exc){return new MethodVisitor(Opcodes.ASM5){
                @Override public void visitInsn(int opcode){if(n.equals("func_76986_a")&&opcode==Opcodes.POP2)calls[8]++;}
                @Override public void visitMethodInsn(int opcode,String owner,String name,String desc,boolean itf){
                    if(n.equals("launch")&&name.equals("canTravelTo"))calls[5]++;
                    if(n.equals("launch")&&name.equals("isDimensionCreated"))throw new AssertionError("launch still needs a listed world");
                    if(n.equals("loadDimensions")&&name.equals("isDimensionCreated"))throw new AssertionError("loading still moves stations");
                    if(!owner.equals("dev/starbridge/legacydock/DockBridge"))return;
                    if(name.equals("sameSystem"))calls[4]++;
                    if(name.equals("shown"))calls[6]++;
                    if(n.equals("isImmune")&&name.equals("needsNoAir"))calls[9]++;
                    if(name.equals("orbited"))calls[7]++;
                    if(name.equals("scanLimit"))calls[0]++;
                    if(name.equals("readAxis"))calls[1]++;
                    if(name.equals("writeAxis"))calls[2]++;
                    if(name.equals("checkSize"))calls[3]++;
                }
            };}
        },0);
        int[] expected=className.endsWith("StorageChunk")?new int[]{0,3,3,1,0,0,0,0,0,0}
            :className.endsWith("EntityRocket")?new int[]{0,0,0,0,1,2,1,0,0,0}
            :className.endsWith("SpaceObject")?new int[]{0,0,0,0,0,0,1,0,0,0}
            :className.endsWith("RenderPlanetarySky")?new int[]{0,0,0,0,0,0,3,2,0,0}
            :className.endsWith("RendererRocket")?new int[]{0,0,0,0,0,0,0,0,1,0}
            :className.endsWith("AtmosphereNeedsSuit")?new int[]{0,0,0,0,0,0,0,0,0,1}
            :className.endsWith("DimensionManager")?new int[10]:new int[]{6,0,0,0,0,0,0,0,0,0};
        require(Arrays.equals(calls,expected),"wrong calls: "+Arrays.toString(calls));
    }
    private static byte[] bytes(InputStream in)throws Exception {
        java.io.ByteArrayOutputStream out=new java.io.ByteArrayOutputStream();byte[] part=new byte[8192];int count;
        while((count=in.read(part))!=-1)out.write(part,0,count);return out.toByteArray();
    }
    public static void main(String[] args)throws Exception {
        try(JarFile ar=new JarFile(Paths.get(args[0]).toFile())) {
            checkOriginalClass(ar,"zmaster587.advancedRocketry.tile.TileRocketBuilder");checkOriginalClass(ar,"zmaster587.advancedRocketry.util.StorageChunk");
            checkOriginalClass(ar,"zmaster587.advancedRocketry.entity.EntityRocket");
            checkOriginalClass(ar,"zmaster587.advancedRocketry.dimension.DimensionManager");
            checkOriginalClass(ar,"zmaster587.advancedRocketry.stations.SpaceObject");
            checkOriginalClass(ar,"zmaster587.advancedRocketry.client.render.planet.RenderPlanetarySky");
            checkOriginalClass(ar,"zmaster587.advancedRocketry.client.render.RendererRocket");
            checkOriginalClass(ar,"zmaster587.advancedRocketry.atmosphere.AtmosphereNeedsSuit");
        }
        for(String jupiter:new String[]{"Jupiter","JupiterEP"})
            require(DockBridge.look(jupiter).equals("GASGIANTBROWN"),jupiter+" looks like "+DockBridge.look(jupiter));
        require(DockBridge.sameSystem(new Moons(),-29,-29),"a world left its own system");
        require(DockBridge.sameSystem(new Moons(),-28,0)&&!DockBridge.sameSystem(new Moons(),-29,0),"original answer lost");
        ByteBuf wire=Unpooled.buffer();int[] values={1,16,64,100,127,128,200,255,256,300};
        for(int size:values)DockBridge.writeAxis(wire,size);
        for(int size:values)require(DockBridge.readAxis(wire)==size,"lost ship axis "+size);
        require(wire.readableBytes()==0,"trailing data");
        DockBridge.checkSize(300,18,41);DockBridge.checkSize(35,12,200);
        try{DockBridge.checkSize(300,64,300);throw new AssertionError("excessive volume");}catch(IllegalArgumentException expected){}
        try{DockBridge.readAxis(Unpooled.wrappedBuffer(new byte[]{0,1,45}));throw new AssertionError("dimension exceeds dock");}catch(IllegalArgumentException expected){}
        System.out.println("Verified eight original AR 1.4.0-32 classes and ten wire axis sizes from 1 through 300");
    }
}
