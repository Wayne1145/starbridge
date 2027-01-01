package dev.starbridge.legacydock;

import net.minecraft.launchwrapper.IClassTransformer;
import org.objectweb.asm.*;

import java.util.Arrays;
import java.util.List;

/**
 * Expands the original powered scan only when the adjacent monitoring station upgrades the machine, lets crewed
 * rockets fly between a station and any world Advanced Rocketry can reach, not only the ones it lists, and keeps
 * a station in orbit of such a world when the save is loaded. It spares monsters that need no air the damage of a vacuum.
 *
 * <p>It also corrects what the pilot sees: their own rocket and seat, the name and look of worlds that Advanced
 * Rocketry does not list, and Galacticraft's destination map.
 */
public final class DockTransformer implements IClassTransformer {
    private static final String TILE="zmaster587.advancedRocketry.tile.TileRocketBuilder";
    private static final String STORAGE="zmaster587.advancedRocketry.util.StorageChunk";
    private static final String ROCKET="zmaster587.advancedRocketry.entity.EntityRocket";
    private static final String WORLDS="zmaster587/advancedRocketry/dimension/DimensionManager";
    private static final String LOOKS="zmaster587/advancedRocketry/dimension/DimensionProperties";
    private static final String STATION="zmaster587.advancedRocketry.stations.SpaceObject";
    private static final String SKY="zmaster587.advancedRocketry.client.render.planet.RenderPlanetarySky";
    private static final String DRAWING="zmaster587.advancedRocketry.client.render.RendererRocket";
    /** Galacticraft's map, and the version GalaxySpace puts in its place. */
    private static final List<String> MAPS=Arrays.asList(
        "micdoodle8.mods.galacticraft.core.client.gui.screen.GuiCelestialSelection",
        "galaxyspace.core.client.gui.screen.GSGuiCelestialSelection");
    private static final String AIR="zmaster587.advancedRocketry.atmosphere.AtmosphereNeedsSuit";
    private static final String ENTITY="net.minecraft.entity.Entity";
    private static final String HOOK="dev/starbridge/legacydock/DockBridge";
    private static final String BUF="Lio/netty/buffer/ByteBuf;";
    @Override public byte[] transform(String raw,String name,byte[] input) {
        if (input!=null&&ENTITY.equals(name)) return saveRidden(input);
        if (input!=null&&ROCKET.equals(name)) return openLaunches(input);
        if (input!=null&&AIR.equals(name)) return spareMonsters(input);
        if (input!=null&&WORLDS.replace('/','.').equals(name)) return keepOrbits(input);
        if (input!=null&&STATION.equals(name)) return showWorld(name,input,"setOrbitingBody",1);
        if (input!=null&&SKY.equals(name)) return showWorld(name,input,"render",5);
        if (input!=null&&DRAWING.equals(name)) return drawInPlace(input);
        if (input!=null&&MAPS.contains(name)) return flattenMap(name,input);
        if (input==null||(!TILE.equals(name)&&!STORAGE.equals(name))) return input;
        boolean tile=TILE.equals(name);
        ClassReader reader=new ClassReader(input);
        ClassWriter writer=new ClassWriter(reader,ClassWriter.COMPUTE_MAXS);
        final int[] changed=new int[3];
        reader.accept(new ClassVisitor(Opcodes.ASM5,writer) {
            @Override public MethodVisitor visitMethod(int access,String method,String descriptor,String signature,String[] exceptions) {
                MethodVisitor next=super.visitMethod(access,method,descriptor,signature,exceptions);
                if(tile && method.equals("getRocketPadBounds") && descriptor.endsWith("III)Lnet/minecraft/util/AxisAlignedBB;")) {
                    return new MethodVisitor(Opcodes.ASM5,next) {
                        @Override public void visitIntInsn(int operation,int value) {
                            if(operation==Opcodes.BIPUSH && value==16) {
                                super.visitVarInsn(Opcodes.ALOAD,1);
                                for(int v=2;v<=4;v++)super.visitVarInsn(Opcodes.ILOAD,v);
                                super.visitMethodInsn(Opcodes.INVOKESTATIC,HOOK,"scanLimit","(Ljava/lang/Object;III)I",false);
                                changed[0]++;
                            } else super.visitIntInsn(operation,value);
                        }
                    };
                }
                if(!tile && descriptor.equals("("+BUF+")V") && (method.equals("readFromNetwork")||method.equals("writeToNetwork"))) {
                    boolean read=method.equals("readFromNetwork");
                    return new MethodVisitor(Opcodes.ASM5,next) {
                        @Override public void visitMethodInsn(int op,String owner,String called,String desc,boolean itf) {
                            if(read && op==Opcodes.INVOKEVIRTUAL && owner.equals("net/minecraft/network/PacketBuffer") && called.equals("readByte") && desc.equals("()B")) {
                                super.visitMethodInsn(Opcodes.INVOKESTATIC,HOOK,"readAxis","("+BUF+")I",false);changed[1]++;
                            } else if(!read && op==Opcodes.INVOKEVIRTUAL && owner.equals("net/minecraft/network/PacketBuffer") && called.equals("writeByte") && desc.equals("(I)"+BUF)) {
                                super.visitMethodInsn(Opcodes.INVOKESTATIC,HOOK,"writeAxis","("+BUF+"I)"+BUF,false);changed[2]++;
                            } else super.visitMethodInsn(op,owner,called,desc,itf);
                        }
                        @Override public void visitFieldInsn(int op,String owner,String field,String desc) {
                            super.visitFieldInsn(op,owner,field,desc);
                            if(read&&op==Opcodes.PUTFIELD&&field.equals("sizeZ")&&desc.equals("I")) {
                                for(String axis:new String[]{"sizeX","sizeY","sizeZ"}) { super.visitVarInsn(Opcodes.ALOAD,0);super.visitFieldInsn(Opcodes.GETFIELD,owner,axis,"I"); }
                                super.visitMethodInsn(Opcodes.INVOKESTATIC,HOOK,"checkSize","(III)V",false);
                            }
                        }
                    };
                }
                return next;
            }
        },0);
        if(tile ? changed[0]!=6 : changed[1]!=3||changed[2]!=3) throw new IllegalStateException("Unsupported Advanced Rocketry release for Starbridge dock: "+name);
        return writer.toByteArray();
    }

    /**
     * Retrofit saves every original entity with the 1.7.10 method that writes nothing for one with a rider. A player who
     * left the game in the seat of a rocket, lander or buggy came back to an empty one without fuel and cargo. The entity
     * now answers with its twin for ridden entities, which writes the same and does not ask for a rider.
     */
    private static byte[] saveRidden(byte[] input) {
        ClassReader reader=new ClassReader(input);
        ClassWriter writer=new ClassWriter(reader,ClassWriter.COMPUTE_MAXS);
        final int[] changed=new int[1];
        reader.accept(new ClassVisitor(Opcodes.ASM5,writer) {
            @Override public MethodVisitor visitMethod(int access,String method,String descriptor,String signature,String[] exceptions) {
                MethodVisitor next=super.visitMethod(access,method,descriptor,signature,exceptions);
                if(!method.equals("func_70039_c")) return next;
                next.visitCode();
                next.visitVarInsn(Opcodes.ALOAD,0);
                next.visitVarInsn(Opcodes.ALOAD,1);
                next.visitMethodInsn(Opcodes.INVOKEVIRTUAL,ENTITY.replace('.','/'),"func_98035_c",descriptor,false);
                next.visitInsn(Opcodes.IRETURN);
                next.visitMaxs(0,0);
                next.visitEnd();
                changed[0]++;
                return null;
            }
        },0);
        if(changed[0]!=1) throw new IllegalStateException("Unsupported Minecraft 1.7.10 class for Starbridge dock: "+ENTITY);
        return writer.toByteArray();
    }

    /**
     * Advanced Rocketry takes over the air of Galacticraft's worlds and hurts every creature without a suit. The monsters
     * that live there died within seconds of appearing, dungeon bosses included, and their drops slowed the server down.
     */
    private static byte[] spareMonsters(byte[] input) {
        ClassReader reader=new ClassReader(input);
        ClassWriter writer=new ClassWriter(reader,ClassWriter.COMPUTE_MAXS);
        final int[] changed=new int[1];
        reader.accept(new ClassVisitor(Opcodes.ASM5,writer) {
            @Override public MethodVisitor visitMethod(int access,String method,String descriptor,String signature,String[] exceptions) {
                MethodVisitor next=super.visitMethod(access,method,descriptor,signature,exceptions);
                if(!method.equals("isImmune")) return next;
                return new MethodVisitor(Opcodes.ASM5,next) {
                    @Override public void visitInsn(int op) {
                        if(op==Opcodes.IRETURN) {
                            super.visitVarInsn(Opcodes.ALOAD,1);
                            super.visitMethodInsn(Opcodes.INVOKESTATIC,HOOK,"needsNoAir","(ZLjava/lang/Object;)Z",false);
                            changed[0]++;
                        }
                        super.visitInsn(op);
                    }
                };
            }
        },0);
        if(changed[0]==0) throw new IllegalStateException("Unsupported Advanced Rocketry release for Starbridge dock: "+AIR);
        return writer.toByteArray();
    }

    /**
     * The launch check already asked canTravelTo. Its second question, whether Advanced Rocketry lists the world,
     * silently grounds every crewed rocket bound for an original world other than the Moon.
     * The rocket also names such a world on its display and seats its pilot at the height of the seat. Retrofit asks for
     * that height but not for the original seat position, and by default gets three quarters of the rocket's height.
     */
    private static byte[] openLaunches(byte[] input) {
        ClassReader reader=new ClassReader(input);
        ClassWriter writer=new ClassWriter(reader,ClassWriter.COMPUTE_MAXS);
        final int[] changed=new int[3];
        reader.accept(new ClassVisitor(Opcodes.ASM5,writer) {
            @Override public void visitEnd() {
                MethodVisitor height=super.visitMethod(Opcodes.ACC_PUBLIC,"func_70042_X","()D",null,null);
                height.visitCode();
                height.visitVarInsn(Opcodes.ALOAD,0);
                height.visitFieldInsn(Opcodes.GETFIELD,ROCKET.replace('.','/'),"stats","Lzmaster587/advancedRocketry/api/StatsRocket;");
                height.visitMethodInsn(Opcodes.INVOKEVIRTUAL,"zmaster587/advancedRocketry/api/StatsRocket","getSeatY","()I",false);
                height.visitInsn(Opcodes.I2D);
                // Retrofit seats a player half a block below this height, the original a quarter below the seat's.
                height.visitLdcInsn(.25D);
                height.visitInsn(Opcodes.DADD);
                height.visitInsn(Opcodes.DRETURN);
                height.visitMaxs(0,0);
                height.visitEnd();
                super.visitEnd();
            }
            @Override public MethodVisitor visitMethod(int access,String method,String descriptor,String signature,String[] exceptions) {
                if(method.equals("func_70042_X")) throw new IllegalStateException("Unsupported Advanced Rocketry release for Starbridge dock: "+ROCKET);
                MethodVisitor next=super.visitMethod(access,method,descriptor,signature,exceptions);
                if(method.equals("getTextOverlay")) return new ShownWorld(next,changed,2);
                if(!method.equals("launch")||!descriptor.equals("()V")) return next;
                return new MethodVisitor(Opcodes.ASM5,next) {
                    @Override public void visitMethodInsn(int op,String owner,String called,String desc,boolean itf) {
                        if(owner.equals(WORLDS)&&called.equals("isDimensionCreated")) {
                            super.visitMethodInsn(op,owner,"canTravelTo",desc,itf);changed[0]++;
                        } else if(owner.equals(WORLDS)&&called.equals("areDimensionsInSamePlanetMoonSystem")) {
                            super.visitMethodInsn(Opcodes.INVOKESTATIC,HOOK,"sameSystem","(Ljava/lang/Object;II)Z",false);changed[1]++;
                        } else super.visitMethodInsn(op,owner,called,desc,itf);
                    }
                };
            }
        },0);
        if(changed[0]!=1||changed[1]!=1||changed[2]!=1) throw new IllegalStateException("Unsupported Advanced Rocketry release for Starbridge dock: "+ROCKET);
        return writer.toByteArray();
    }

    /**
     * Loading a save sends every station that orbits a world Advanced Rocketry does not list back to the Earth.
     * Other mods register their worlds after this point, so the check cannot be right yet. Starbridge makes it
     * once the server has started.
     */
    private static byte[] keepOrbits(byte[] input) {
        ClassReader reader=new ClassReader(input);
        ClassWriter writer=new ClassWriter(reader,ClassWriter.COMPUTE_MAXS);
        final int[] changed=new int[1];
        reader.accept(new ClassVisitor(Opcodes.ASM5,writer) {
            @Override public MethodVisitor visitMethod(int access,String method,String descriptor,String signature,String[] exceptions) {
                MethodVisitor next=super.visitMethod(access,method,descriptor,signature,exceptions);
                if(!method.equals("loadDimensions")||!descriptor.equals("(Ljava/lang/String;)Z")) return next;
                return new MethodVisitor(Opcodes.ASM5,next) {
                    @Override public void visitMethodInsn(int op,String owner,String called,String desc,boolean itf) {
                        if(owner.equals(WORLDS)&&called.equals("isDimensionCreated")) {
                            super.visitInsn(Opcodes.POP2);super.visitInsn(Opcodes.ICONST_1);changed[0]++;
                        } else super.visitMethodInsn(op,owner,called,desc,itf);
                    }
                };
            }
        },0);
        if(changed[0]!=1) throw new IllegalStateException("Unsupported Advanced Rocketry release for Starbridge dock: "+WORLDS);
        return writer.toByteArray();
    }

    /** Asks DockBridge for a world's name and look. Advanced Rocketry answers the Earth for every world it does not list. */
    private static final class ShownWorld extends MethodVisitor {
        private final int[] changed;
        private final int slot;
        ShownWorld(MethodVisitor next,int[] changed,int slot) {super(Opcodes.ASM5,next);this.changed=changed;this.slot=slot;}
        @Override public void visitMethodInsn(int op,String owner,String called,String desc,boolean itf) {
            if(owner.equals(WORLDS)&&called.equals("getDimensionProperties")&&desc.equals("(I)L"+LOOKS+";")) {
                super.visitMethodInsn(Opcodes.INVOKESTATIC,HOOK,"shown","(Ljava/lang/Object;I)Ljava/lang/Object;",false);
            } else if(owner.equals(LOOKS)&&called.equals("getParentProperties")) {
                super.visitMethodInsn(Opcodes.INVOKESTATIC,HOOK,"orbited","(Ljava/lang/Object;)Ljava/lang/Object;",false);
            } else {
                super.visitMethodInsn(op,owner,called,desc,itf);
                return;
            }
            super.visitTypeInsn(Opcodes.CHECKCAST,LOOKS);
            changed[slot]++;
        }
    }

    /** The sky under a station, and the world a client is told that its station orbits. */
    private static byte[] showWorld(String name,byte[] input,String where,int expected) {
        ClassReader reader=new ClassReader(input);
        ClassWriter writer=new ClassWriter(reader,ClassWriter.COMPUTE_MAXS);
        final int[] changed=new int[1];
        reader.accept(new ClassVisitor(Opcodes.ASM5,writer) {
            @Override public MethodVisitor visitMethod(int access,String method,String descriptor,String signature,String[] exceptions) {
                MethodVisitor next=super.visitMethod(access,method,descriptor,signature,exceptions);
                return method.equals(where) ? new ShownWorld(next,changed,0) : next;
            }
        },0);
        if(changed[0]!=expected) throw new IllegalStateException("Unsupported Advanced Rocketry release for Starbridge dock: "+name);
        return writer.toByteArray();
    }

    /**
     * The original draws the pilot's own rocket at a height measured from their eyes. Retrofit draws every entity from
     * its own position, so the same shift sinks the rocket into the ground.
     */
    private static byte[] drawInPlace(byte[] input) {
        ClassReader reader=new ClassReader(input);
        ClassWriter writer=new ClassWriter(reader,ClassWriter.COMPUTE_MAXS);
        final int[] changed=new int[1];
        reader.accept(new ClassVisitor(Opcodes.ASM5,writer) {
            @Override public MethodVisitor visitMethod(int access,String method,String descriptor,String signature,String[] exceptions) {
                MethodVisitor next=super.visitMethod(access,method,descriptor,signature,exceptions);
                if(!method.equals("func_76986_a")) return next;
                return new MethodVisitor(Opcodes.ASM5,next) {
                    @Override public void visitVarInsn(int op,int variable) {
                        if(op==Opcodes.DSTORE&&variable==4) {super.visitInsn(Opcodes.POP2);changed[0]++;}
                        else super.visitVarInsn(op,variable);
                    }
                };
            }
        },0);
        if(changed[0]!=1) throw new IllegalStateException("Unsupported Advanced Rocketry release for Starbridge dock: "+DRAWING);
        return writer.toByteArray();
    }

    /**
     * The map moves everything 9,000 units away and brings it back with its own projection. Retrofit drops that
     * projection, and the modern screen cuts off whatever lies so deep. The map draws back to front without a depth
     * test, so its camera can squash the depth to nothing instead.
     */
    private static byte[] flattenMap(String name,byte[] input) {
        ClassReader reader=new ClassReader(input);
        ClassWriter writer=new ClassWriter(reader,ClassWriter.COMPUTE_MAXS);
        final int[] changed=new int[2];
        reader.accept(new ClassVisitor(Opcodes.ASM5,writer) {
            @Override public MethodVisitor visitMethod(int access,String method,String descriptor,String signature,String[] exceptions) {
                MethodVisitor next=super.visitMethod(access,method,descriptor,signature,exceptions);
                return new MethodVisitor(Opcodes.ASM5,next) {
                    @Override public void visitLdcInsn(Object value) {
                        if(!Float.valueOf(-9000F).equals(value)) {super.visitLdcInsn(value);return;}
                        // Scale by (1, 1, 0) where the original moves by (0, 0, -9000).
                        super.visitInsn(Opcodes.POP2);
                        super.visitInsn(Opcodes.FCONST_1);super.visitInsn(Opcodes.FCONST_1);super.visitInsn(Opcodes.FCONST_0);
                        changed[0]++;
                    }
                    @Override public void visitMethodInsn(int op,String owner,String called,String desc,boolean itf) {
                        boolean camera=changed[0]>changed[1]&&owner.equals("org/lwjgl/util/vector/Matrix4f")&&called.equals("translate");
                        if(camera) changed[1]++;
                        super.visitMethodInsn(op,owner,camera?"scale":called,desc,itf);
                    }
                };
            }
        },0);
        if(changed[0]!=1||changed[1]!=1) throw new IllegalStateException("Unsupported destination map for Starbridge dock: "+name);
        return writer.toByteArray();
    }
}
