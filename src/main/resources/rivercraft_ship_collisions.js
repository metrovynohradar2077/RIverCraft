function initializeCoreMod() {
    var Opcodes = Java.type('org.objectweb.asm.Opcodes');
    var InsnList = Java.type('org.objectweb.asm.tree.InsnList');
    var VarInsnNode = Java.type('org.objectweb.asm.tree.VarInsnNode');
    var MethodInsnNode = Java.type('org.objectweb.asm.tree.MethodInsnNode');
    var ASMAPI = Java.type('net.minecraftforge.coremod.api.ASMAPI');
    var motion = 'com/rivercraft/fishing/ShipMotion';
    var vec = 'Lnet/minecraft/world/phys/Vec3;';
    var mover = 'Lnet/minecraft/world/entity/MoverType;';
    var player = 'Lnet/minecraft/server/level/ServerPlayer;';
    return {
        sweepPlayerMovement: {
            target: {
                type: 'METHOD', class: 'net.minecraft.world.entity.Entity',
                methodName: 'm_6478_', methodDesc: '(' + mover + vec + ')V'
            },
            transformer: function (method) {
                var moves = 0, velocities = 0;
                var instructions = method.instructions.toArray();
                for (var i = 0; i < instructions.length; i++) {
                    var node = instructions[i];
                    if (!(node instanceof MethodInsnNode)) continue;
                    if (node.name === ASMAPI.mapMethod('m_20272_') && node.desc === '(' + vec + ')' + vec) {
                        method.instructions.set(node, new MethodInsnNode(Opcodes.INVOKESTATIC, motion, 'moveWithCollision',
                            '(Lnet/minecraft/world/entity/Entity;' + vec + ')' + vec, false));
                        moves++;
                    } else if (node.name === ASMAPI.mapMethod('m_20334_') && node.desc === '(DDD)V') {
                        method.instructions.set(node, new MethodInsnNode(Opcodes.INVOKESTATIC, motion, 'wallVelocity',
                            '(Lnet/minecraft/world/entity/Entity;DDD)V', false));
                        velocities++;
                    }
                }
                if (moves !== 1 || velocities !== 1) throw 'RiverCraft could not locate the movement sweep';
                return method;
            }
        },
        reconcileShipMovement: {
            target: {
                type: 'METHOD', class: 'net.minecraft.server.network.ServerGamePacketListenerImpl',
                methodName: 'm_7185_', methodDesc: '(Lnet/minecraft/network/protocol/game/ServerboundMovePlayerPacket;)V'
            },
            transformer: function (method) {
                var FieldInsnNode = Java.type('org.objectweb.asm.tree.FieldInsnNode');
                var found = 0;
                var instructions = method.instructions.toArray();
                for (var index = 0; index < instructions.length; index++) {
                    var node = instructions[index];
                    if (!(node instanceof MethodInsnNode) || node.name !== ASMAPI.mapMethod('m_6478_')
                        || node.desc !== '(' + mover + vec + ')V') continue;
                    // The first three doubles are the clamped packet coordinates in 1.20.1.
                    // Check the bytecode layout before using them.
                    var stores = 0;
                    for (var cursor = 0; cursor < index; cursor++) {
                        var scan = instructions[cursor];
                        if (scan.getOpcode() === Opcodes.DSTORE && (scan.var === 3 || scan.var === 5 || scan.var === 7)) stores++;
                    }
                    if (stores !== 3) throw 'RiverCraft could not locate the packet position locals';
                    var hook = new InsnList();
                    var scratch = method.maxLocals++;
                    hook.add(new VarInsnNode(Opcodes.ALOAD, 0));
                    hook.add(new FieldInsnNode(Opcodes.GETFIELD, 'net/minecraft/server/network/ServerGamePacketListenerImpl',
                        ASMAPI.mapField('f_9743_'), player));
                    hook.add(new VarInsnNode(Opcodes.DLOAD, 3));
                    hook.add(new VarInsnNode(Opcodes.DLOAD, 5));
                    hook.add(new VarInsnNode(Opcodes.DLOAD, 7));
                    hook.add(new MethodInsnNode(Opcodes.INVOKESTATIC, motion, 'packetPosition', '(' + player + 'DDD)' + vec, false));
                    hook.add(new VarInsnNode(Opcodes.ASTORE, scratch));
                    for (var i = 0; i < 3; i++) {
                        hook.add(new VarInsnNode(Opcodes.ALOAD, scratch));
                        hook.add(new FieldInsnNode(Opcodes.GETFIELD, 'net/minecraft/world/phys/Vec3',
                            ASMAPI.mapField(['f_82479_', 'f_82480_', 'f_82481_'][i]), 'D'));
                        hook.add(new VarInsnNode(Opcodes.DSTORE, 3 + i * 2));
                    }
                    var move = new MethodInsnNode(Opcodes.INVOKESTATIC, motion, 'packetMove',
                        '(' + player + mover + vec + ')V', false);
                    method.instructions.set(node, move);
                    method.instructions.insert(move, hook);
                    method.maxStack = Math.max(method.maxStack, 7);
                    found++;
                }
                if (found !== 1) throw 'RiverCraft could not locate the server movement call';
                return method;
            }
        },
        validateOrientedHull: {
            target: {
                type: 'METHOD', class: 'net.minecraft.server.network.ServerGamePacketListenerImpl',
                methodName: 'm_288208_',
                methodDesc: '(Lnet/minecraft/world/level/LevelReader;Lnet/minecraft/world/phys/AABB;DDD)Z'
            },
            transformer: function (method) {
                var FieldInsnNode = Java.type('org.objectweb.asm.tree.FieldInsnNode');
                var calls = 0;
                var instructions = method.instructions.toArray();
                for (var i = 0; i < instructions.length; i++) {
                    var node = instructions[i];
                    if (node instanceof MethodInsnNode && node.name === ASMAPI.mapMethod('m_186431_')) {
                        method.instructions.set(node, new MethodInsnNode(Opcodes.INVOKESTATIC, motion, 'packetBlockCollisions',
                            '(Lnet/minecraft/world/level/LevelReader;Lnet/minecraft/world/entity/Entity;Lnet/minecraft/world/phys/AABB;)Ljava/lang/Iterable;', false));
                        calls++;
                    } else if (node.getOpcode() === Opcodes.IRETURN) {
                        var hook = new InsnList();
                        hook.add(new VarInsnNode(Opcodes.ALOAD, 0));
                        hook.add(new FieldInsnNode(Opcodes.GETFIELD, 'net/minecraft/server/network/ServerGamePacketListenerImpl',
                            ASMAPI.mapField('f_9743_'), player));
                        hook.add(new VarInsnNode(Opcodes.ALOAD, 2));
                        hook.add(new VarInsnNode(Opcodes.DLOAD, 3));
                        hook.add(new VarInsnNode(Opcodes.DLOAD, 5));
                        hook.add(new VarInsnNode(Opcodes.DLOAD, 7));
                        hook.add(new MethodInsnNode(Opcodes.INVOKESTATIC, motion, 'packetCollision',
                            '(Z' + player + 'Lnet/minecraft/world/phys/AABB;DDD)Z', false));
                        method.instructions.insertBefore(node, hook);
                    }
                }
                method.maxStack = Math.max(method.maxStack, 9);
                if (calls !== 1) throw 'RiverCraft could not locate the server collision check';
                return method;
            }
        },
        addDeckCollisions: {
            target: {
                type: 'METHOD',
                class: 'net.minecraft.world.level.EntityGetter',
                methodName: 'm_183134_',
                methodDesc: '(Lnet/minecraft/world/entity/Entity;Lnet/minecraft/world/phys/AABB;)Ljava/util/List;'
            },
            transformer: function (method) {
                var all = method.instructions.toArray();
                for (var i = 0; i < all.length; i++) {
                    if (all[i].getOpcode() !== Opcodes.ARETURN) continue;
                    var hook = new InsnList();
                    hook.add(new VarInsnNode(Opcodes.ALOAD, 0));
                    hook.add(new VarInsnNode(Opcodes.ALOAD, 1));
                    hook.add(new VarInsnNode(Opcodes.ALOAD, 2));
                    hook.add(new MethodInsnNode(Opcodes.INVOKESTATIC, 'com/rivercraft/fishing/ShipCollision', 'append',
                        '(Ljava/util/List;Lnet/minecraft/world/level/EntityGetter;Lnet/minecraft/world/entity/Entity;Lnet/minecraft/world/phys/AABB;)Ljava/util/List;', false));
                    method.instructions.insertBefore(all[i], hook);
                }
                method.maxStack = Math.max(method.maxStack, 4);
                return method;
            }
        },
        recogniseDeckSupport: {
            target: {
                type: 'METHOD',
                class: 'net.minecraft.server.network.ServerGamePacketListenerImpl',
                methodName: 'm_9793_',
                methodDesc: '(Lnet/minecraft/world/entity/Entity;)Z'
            },
            transformer: function (method) {
                var all = method.instructions.toArray();
                for (var i = 0; i < all.length; i++) {
                    if (all[i].getOpcode() !== Opcodes.IRETURN) continue;
                    var hook = new InsnList();
                    hook.add(new VarInsnNode(Opcodes.ALOAD, 1));
                    hook.add(new MethodInsnNode(Opcodes.INVOKESTATIC, 'com/rivercraft/fishing/ShipCollision', 'noSupport',
                        '(ZLnet/minecraft/world/entity/Entity;)Z', false));
                    method.instructions.insertBefore(all[i], hook);
                }
                method.maxStack = Math.max(method.maxStack, 2);
                return method;
            }
        },
        observeServerCorrection: {
            target: {
                type: 'METHOD',
                class: 'net.minecraft.client.multiplayer.ClientPacketListener',
                methodName: 'm_5682_',
                methodDesc: '(Lnet/minecraft/network/protocol/game/ClientboundPlayerPositionPacket;)V'
            },
            transformer: function (method) {
                var setPos = ASMAPI.mapMethod('m_6034_');
                var calls = 0;
                var all = method.instructions.toArray();
                for (var i = 0; i < all.length; i++) {
                    var node = all[i];
                    if (node instanceof MethodInsnNode && node.name === setPos && node.desc === '(DDD)V') {
                        method.instructions.set(node, new MethodInsnNode(Opcodes.INVOKESTATIC, motion, 'clientServerCorrection',
                            '(Lnet/minecraft/world/entity/player/Player;DDD)V', false));
                        calls++;
                    }
                }
                if (calls !== 1) throw 'RiverCraft could not locate client server correction call';
                return method;
            }
        }
    };
}
