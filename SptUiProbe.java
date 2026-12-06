package newtest;

import arc.Core;
import arc.files.Fi;
import arc.func.Cons;
import arc.graphics.Pixmap;
import arc.graphics.PixmapIO;
import arc.input.KeyCode;
import arc.math.geom.Vec2;
import arc.scene.Element;
import arc.scene.Group;
import arc.scene.event.ClickListener;
import arc.scene.event.EventListener;
import arc.scene.event.InputEvent;
import arc.scene.ui.Button;
import arc.scene.ui.Dialog;
import arc.scene.ui.Label;
import arc.scene.ui.ScrollPane;
import arc.scene.ui.Slider;
import arc.scene.ui.TextArea;
import arc.scene.ui.TextButton;
import arc.scene.ui.TextField;
import arc.struct.Seq;
import java.io.File;
import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.nio.file.StandardOpenOption;
import java.util.ArrayList;
import java.util.Date;
import java.util.List;
import mindustry.Vars;
import mindustry.content.Blocks;
import mindustry.core.World;
import mindustry.ctype.Content;
import mindustry.entities.units.BuildPlan;
import mindustry.entities.units.WeaponMount;
import mindustry.game.Rules;
import mindustry.game.Team;
import mindustry.gen.Groups;
import mindustry.gen.Unit;
import mindustry.input.DesktopInput;
import mindustry.input.InputHandler;
import mindustry.input.PlaceMode;
import mindustry.type.Item;
import mindustry.type.Liquid;
import mindustry.type.StatusEffect;
import mindustry.type.UnitType;
import mindustry.type.Weapon;
import mindustry.type.Weather;
import mindustry.world.Block;
import mindustry.world.Tile;

public class SptUiProbe {
   private static final File DUMP = dumpFile();
   private static volatile boolean navConsumed = false;
   private static final Object navLock = new Object();
   static int dumpCount = 0;

   public static File dumpFile() {
      return new File(System.getProperty("user.home"), "Desktop/框架/spt_ui_dump.txt");
   }

   private static boolean claimNav(Fi var0) {
      synchronized (navLock) {
         if (var0.exists() && !navConsumed) {
            navConsumed = true;
            return true;
         } else {
            return false;
         }
      }
   }

   public static void maybeRun() {
      try {
         Fi var0 = Vars.modDirectory.child(".spt_ui.txt");
         if (claimNav(var0)) {
            Core.app.post(() -> {
               try {
                  runNav(var0);
               } finally {
                  navConsumed = false;
               }
            });
         }

         Thread var1 = new Thread(() -> {
            while (true) {
               try {
                  Thread.sleep(500L);

                  try {
                     Fi var0x = Vars.modDirectory.child("spt_ready.txt");
                     var0x.writeString("ready @ " + new Date() + "\n", false);
                  } catch (Throwable var1x) {
                  }

                  Fi var3 = Vars.modDirectory.child(".spt_ui.txt");
                  if (claimNav(var3)) {
                     Core.app.post(() -> {
                        try {
                           runNav(var3);
                        } finally {
                           navConsumed = false;
                        }
                     });
                  }
               } catch (Throwable var2x) {
               }
            }
         }, "spt-watcher");
         var1.setDaemon(true);
         var1.start();
      } catch (Throwable var2) {
      }
   }

   static void runNav(Fi var0) {
      try {
         DUMP.delete();
      } catch (Throwable var2) {
      }

      dumpCount = 0;
      new Thread(
            () -> {
               try {
                  appendLog("# SPT probe start @ " + new Date());
                  String var1 = var0.readString();

                  try {
                     var0.delete();
                  } catch (Throwable var48) {
                  }

                  try {
                     if (var0.exists()) {
                        Fi var52 = Vars.modDirectory.child(".spt_ui_done.txt");

                        try {
                           var0.moveTo(var52);
                        } catch (Throwable var46) {
                        }

                        try {
                           var52.delete();
                        } catch (Throwable var45) {
                        }

                        if (var0.exists()) {
                           appendLog("# WARN 指令文件删除失败（watcher 可能复发）: " + var0.absolutePath());
                        }
                     }
                  } catch (Throwable var47) {
                  }

                  if (!var1.isEmpty() && var1.charAt(0) == '\ufeff') {
                     var1 = var1.substring(1);
                  }

                  String[] var53 = var1.split("\r?\n");

                  for (String var6 : var53) {
                     try {
                        Thread.sleep(200L);
                     } catch (Exception var44) {
                     }

                     var6 = var6.trim();
                     if (!var6.isEmpty()) {
                        String[] var7 = var6.split("=", 2);
                        String var8 = var7[0].trim().toLowerCase();
                        String var9 = var7.length > 1 ? var7[1].trim() : "";
                        if (var8.equals("open")) {
                           String[] var10 = var9.split("\\|", 2);
                           String var11 = var10[0].trim().toLowerCase();
                           String var12 = var10.length > 1 ? var10[1].trim() : "";
                           Core.app.post(() -> openUi(var11, var12));
                        } else if (var8.equals("scl")) {
                           try {
                              appendLog("# Draw.scl=" + arc.graphics.g2d.Draw.scl
                                 + " xscl=" + arc.graphics.g2d.Draw.xscl
                                 + " yscl=" + arc.graphics.g2d.Draw.yscl);
                              for (mindustry.type.UnitType t : mindustry.Vars.content.units()) {
                                 if (!t.name.startsWith("111111111")) continue;
                                 appendLog("# unit " + t.name
                                    + " region=" + (t.region == null ? "null" : t.region.width + "x" + t.region.height)
                                    + " scl=" + (t.region == null ? -1f : t.region.scl())
                                    + " scaleField=" + (t.region == null ? -1f : t.region.scale));
                                 for (mindustry.type.Weapon w : t.weapons) {
                                    appendLog("#   weapon " + w.name
                                       + " region=" + (w.region == null ? "null" : w.region.width + "x" + w.region.height)
                                       + " scl=" + (w.region == null ? -1f : w.region.scl())
                                       + " scaleField=" + (w.region == null ? -1f : w.region.scale));
                                 }
                              }
                           } catch (Throwable t) {
                              appendLog("# scl 失败: " + t);
                           }
                        } else if (var8.equals("click")) {
                           Core.app.post(() -> clickButton(var9));
                        } else if (var8.equals("toggle")) {
                           Core.app.post(() -> toggleButton(var9));
                        } else if (var8.equals("snapshot")) {
                           Core.app.post(SptUiProbe::snapshotState);
                        } else if (var8.equals("key")) {
                           KeyCode var56 = keyCodeOf(var9);
                           Core.app.post(() -> {
                              try {
                                 Core.input.keyDown(var56);
                              } catch (Throwable var3) {
                              }

                              try {
                                 Core.scene.keyDown(var56);
                                 Core.scene.keyUp(var56);
                              } catch (Throwable var2xx) {
                              }
                           });
                        } else if (var8.equals("tap")) {
                           String[] var57 = var9.split(",", 2);
                           int var65 = Integer.parseInt(var57[0].trim());
                           int var74 = Integer.parseInt(var57[1].trim());
                           Core.app.post(() -> {
                              appendLog("# SPT tap OK: (" + var65 + "," + var74 + ")");
                              Core.scene.touchDown(var65, var74, 0, KeyCode.mouseLeft);
                              Core.scene.touchUp(var65, var74, 0, KeyCode.mouseLeft);

                              try {
                                 if (Vars.state.isPlaying() && Vars.control.input != null) {
                                    Vars.control.input.touchDown(var65, var74, 0, KeyCode.mouseLeft);
                                    Vars.control.input.touchUp(var65, var74, 0, KeyCode.mouseLeft);
                                 }
                              } catch (Throwable var3) {
                                 appendLog("# tap 游戏层异常: " + var3);
                              }
                           });
                        } else if (var8.equals("type")) {
                           String[] var58 = var9.split("\\|", 2);
                           String var66 = var58[0].trim();
                           String var75 = var58.length > 1 ? var58[1].trim() : "";
                           Core.app.post(() -> typeInto(var66, var75));
                        } else if (var8.equals("drag")) {
                           String[] var59 = var9.split("\\|", 2);
                           int var67 = Integer.parseInt(var59[0].trim());
                           String[] var76 = var59[1].split(",");
                           float var13 = Float.parseFloat(var76[0].trim());
                           float var14 = Float.parseFloat(var76[1].trim());
                           Core.app.post(() -> dragRing(var67, var13, var14));
                        } else if (var8.equals("dragarrow")) {
                           String[] var60 = var9.split("\\|", 2);
                           int var68 = Integer.parseInt(var60[0].trim());
                           String[] var77 = var60[1].split(",");
                           float var82 = Float.parseFloat(var77[0].trim());
                           float var85 = Float.parseFloat(var77[1].trim());
                           Core.app.post(() -> dragArrow(var68, var82, var85));
                        } else if (var8.equals("dragrect")) {
                           String[] var61 = var9.split("\\|", 2);
                           int var69 = Integer.parseInt(var61[0].trim());
                           String[] var78 = var61[1].split(",");
                           float var83 = Float.parseFloat(var78[0].trim());
                           float var86 = Float.parseFloat(var78[1].trim());
                           Core.app.post(() -> dragRect(var69, var83, var86));
                        } else if (var8.equals("dragarc")) {
                           String[] var62 = var9.split(",");
                           float var70 = Float.parseFloat(var62[0].trim());
                           float var79 = Float.parseFloat(var62[1].trim());
                           Core.app.post(() -> dragArc(var70, var79));
                        } else if (var8.equals("wait")) {
                           sleepMs(var9);
                        } else if (var8.equals("waitfor")) {
                           String[] var63 = var9.split("\\|", 2);
                           String var71 = var63[0].trim();
                           float var80 = var63.length > 1 ? Float.parseFloat(var63[1].trim()) : 10.0F;
                           waitForText(var71, var80);
                        } else if (var8.equals("waitplay")) {
                           float var64 = var9.isEmpty() ? 30.0F : Float.parseFloat(var9.trim());
                           long var72 = System.currentTimeMillis() + (long)(var64 * 1000.0F);
                           boolean var84 = false;

                           while (System.currentTimeMillis() < var72) {
                              try {
                                 if (Vars.state.isPlaying() && Vars.player != null) {
                                    var84 = true;
                                    break;
                                 }
                              } catch (Throwable var49) {
                              }

                              try {
                                 Thread.sleep(500L);
                              } catch (Exception var43) {
                              }
                           }

                           appendLog(var84 ? "# 游玩就绪 OK（waitplay " + var64 + "s）" : "# 游玩就绪 超时（waitplay " + var64 + "s）");
                        } else if (var8.equals("dump")) {
                           sleepMs(var9);
                           Core.app.post(SptUiProbe::dumpScene);
                        } else if (var8.equals("dumpcontent")) {
                           Core.app.post(SptUiProbe::dumpContent);
                        } else if (var8.equals("dumpworld")) {
                           Core.app.post(SptUiProbe::dumpWorld);
                        } else if (var8.equals("dumpstate")) {
                           Core.app.post(SptUiProbe::dumpState);
                        } else if (var8.equals("selectblock")) {
                           Core.app.post(() -> {
                              try {
                                 Block var1x = Vars.content.block(var9);
                                 if (var1x != null) {
                                    Vars.control.input.block = var1x;
                                    if (Vars.control.input instanceof DesktopInput) {
                                       ((DesktopInput)Vars.control.input).mode = PlaceMode.placing;
                                    }

                                    appendLog("# selectblock OK: " + var9 + " mode=placing");
                                 } else {
                                    appendLog("# selectblock 未找到: " + var9);
                                 }
                              } catch (Throwable var2xx) {
                                 appendLog("# selectblock 异常: " + var2xx);
                              }
                           });
                        } else if (var8.equals("tapc")) {
                           Core.app.post(() -> {
                              int var0xx = Core.graphics.getWidth() / 2;
                              int var1x = Core.graphics.getHeight() / 2;
                              appendLog("# tapc OK: (" + var0xx + "," + var1x + ")");
                              Core.scene.touchDown(var0xx, var1x, 0, KeyCode.mouseLeft);
                              Core.scene.touchUp(var0xx, var1x, 0, KeyCode.mouseLeft);

                              try {
                                 if (Vars.state.isPlaying() && Vars.control.input != null) {
                                    Vars.control.input.touchDown(var0xx, var1x, 0, KeyCode.mouseLeft);
                                    Vars.control.input.touchUp(var0xx, var1x, 0, KeyCode.mouseLeft);
                                 }
                              } catch (Throwable var3) {
                                 appendLog("# tapc 游戏层异常: " + var3);
                              }
                           });
                        } else if (var8.equals("deleteblock")) {
                           Core.app.post(() -> {
                              try {
                                 if (!Vars.state.isPlaying()) {
                                    appendLog("# deleteblock 非游玩状态");
                                    return;
                                 }

                                 byte var1x = 10;
                                 int var2xx = Vars.player.tileX();
                                 int var3 = Vars.player.tileY();

                                 for (int var4 = var2xx - var1x; var4 <= var2xx + var1x; var4++) {
                                    for (int var5 = var3 - var1x; var5 <= var3 + var1x; var5++) {
                                       Tile var6x = Vars.world.tile(var4, var5);
                                       if (var6x != null && var6x.block() != null && var6x.block().name.equals(var9) && var6x.isCenter()) {
                                          var6x.setBlock(Blocks.air);
                                          appendLog("# deleteblock OK: " + var9 + " @ " + var4 + "," + var5 + " -> air");
                                          return;
                                       }
                                    }
                                 }

                                 appendLog("# deleteblock 未找到: " + var9);
                              } catch (Throwable var7x) {
                                 appendLog("# deleteblock 异常: " + var7x);
                              }
                           });
                        } else if (var8.equals("spawnunit")) {
                           Core.app
                              .post(
                                 () -> {
                                    try {
                                       String var1x = var9;
                                       String var2xx = null;
                                       int var3 = var9.indexOf(64);
                                       if (var3 >= 0) {
                                          var1x = var9.substring(0, var3).trim();
                                          var2xx = var9.substring(var3 + 1).trim();
                                       }

                                       UnitType var4 = null;

                                       for (UnitType var6x : Vars.content.units()) {
                                          if (var6x != null && var6x.name != null && var6x.name.equals(var1x)) {
                                             var4 = var6x;
                                             break;
                                          }
                                       }

                                       if (var4 == null) {
                                          appendLog("# spawnunit 未找到单位: " + var1x);
                                          return;
                                       }

                                       int var18;
                                       int var19;
                                       if (var2xx != null) {
                                          String[] var20 = var2xx.split(",", 2);
                                          var18 = Integer.parseInt(var20[0].trim());
                                          var19 = Integer.parseInt(var20[1].trim());
                                       } else {
                                          int var7x = (int)(Vars.player.x / 8.0F);
                                          int var8x = (int)(Vars.player.y / 8.0F);
                                          var18 = var7x;
                                          var19 = var8x;
                                          int var9x = -1;
                                          int var10x = -1;
                                          int var11x = 3;

                                          for (int var12x = 0; var12x < Vars.world.width() && var9x < 0; var12x++) {
                                             for (int var13x = 0; var13x < Vars.world.height() && var9x < 0; var13x++) {
                                                Tile var14x = Vars.world.tile(var12x, var13x);
                                                if (var14x != null && var14x.block() != null && var14x.block().name.contains("core") && var14x.isCenter()) {
                                                   var9x = var12x;
                                                   var10x = var13x;
                                                   var11x = Math.max(3, var14x.block().size / 2 + 2);
                                                }
                                             }
                                          }

                                          byte var22 = -1;

                                          for (int var23 = 1; var23 <= 20 && var22 < 0; var23++) {
                                             for (int var24 = -var23; var24 <= var23 && var22 < 0; var24++) {
                                                for (int var15 = -var23; var15 <= var23 && var22 < 0; var15++) {
                                                   if (Math.max(Math.abs(var24), Math.abs(var15)) == var23
                                                      && (var9x < 0 || Math.abs(var7x + var24 - var9x) > var11x || Math.abs(var8x + var15 - var10x) > var11x)) {
                                                      Tile var16 = Vars.world.tile(var7x + var24, var8x + var15);
                                                      if (var16 != null && var16.block() != null && var16.block().name.equals("air") && !var16.solid()) {
                                                         var18 = var7x + var24;
                                                         var19 = var8x + var15;
                                                         var22 = 1;
                                                      }
                                                   }
                                                }
                                             }
                                          }

                                          appendLog("# spawnunit 选点: 玩家(" + var7x + "," + var8x + ") -> (" + var18 + "," + var19 + ")");
                                       }

                                       Unit var21 = var4.spawn(Team.sharded, (float)var18 * 8.0F + 4.0F, (float)var19 * 8.0F + 4.0F);
                                       appendLog("# spawnunit OK: " + var1x + " @ " + var18 + "," + var19 + " id=" + var21.id);
                                    } catch (Throwable var17) {
                                       appendLog("# spawnunit 异常: " + var17);
                                    }
                                 }
                              );
                        } else if (var8.equals("deleteunit")) {
                           Core.app.post(() -> {
                              try {
                                 if (!Vars.state.isPlaying()) {
                                    appendLog("# deleteunit 非游玩状态");
                                    return;
                                 }

                                 Unit var1x = null;

                                 for (Unit var3 : Groups.unit) {
                                    if (var3 != null && var3.type != null && var3.type.name != null && var3.type.name.equals(var9)) {
                                       var1x = var3;
                                       break;
                                    }
                                 }

                                 if (var1x == null) {
                                    appendLog("# deleteunit 未找到: " + var9);
                                    return;
                                 }

                                 var1x.remove();
                                 appendLog("# deleteunit OK: " + var9 + " id=" + var1x.id);
                              } catch (Throwable var4) {
                                 appendLog("# deleteunit 异常: " + var4);
                              }
                           });
                        } else if (var8.equals("setunitrot")) {
                           Core.app.post(() -> {
                              try {
                                 String arg = var9 == null ? "0" : var9.trim();
                                 float deg = Float.parseFloat(arg);
                                 int n = 0;
                                 for (Unit u : Groups.unit) {
                                    if (u.type.name.contains("flying") || u.type.name.startsWith("111111111")) {
                                       u.rotation = deg;
                                       u.vel.setZero();
                                       n++;
                                    }
                                 }
                                 appendLog("# setunitrot " + deg + "° 应用于 " + n + " 个单位");
                              } catch (Throwable t) {
                                 appendLog("# setunitrot 异常: " + t);
                              }
                           });
                        } else if (var8.equals("dumpunit")) {
                           Core.app
                              .post(
                                 () -> {
                                    try {
                                       if (!Vars.state.isPlaying()) {
                                          appendLog("# dumpunit 非游玩状态");
                                          return;
                                       }
                                       // 相机倍率：1 世界单位 = 多少屏幕像素
                                       appendLog("# camera camerascale=" + mindustry.Vars.renderer.camerascale
                                          + " targetscale=" + mindustry.Vars.renderer.targetscale
                                          + " screen=" + Core.graphics.getWidth() + "x" + Core.graphics.getHeight());

                                       int var0xx = 0;

                                       for (Unit var2xx : Groups.unit) {
                                          appendLog(
                                             "# unit "
                                                + ++var0xx
                                                + ": type="
                                                + var2xx.type.name
                                                + " team="
                                                + var2xx.team()
                                                + " pos=("
                                                + Math.round(var2xx.x())
                                                + ","
                                                + Math.round(var2xx.y())
                                                + ")"
                                          );
                                          if (var2xx.type.region != null) {
                                             appendLog("#   bodyRegion=" + var2xx.type.region.width + "x" + var2xx.type.region.height);
                                          }

                                          if (var2xx.mounts != null) {
                                             for (WeaponMount var6x : var2xx.mounts) {
                                                if (var6x != null && var6x.weapon != null) {
                                                   Weapon var7x = var6x.weapon;
                                                   String var8x = "0x0";
                                                   if (var7x.region != null) {
                                                      var8x = var7x.region.width + "x" + var7x.region.height;
                                                   }

                                                   float wdx = arc.math.Angles.trnsx(var6x.rotation - 90.0F, var7x.x, var7x.y);
                                                   float wdy = arc.math.Angles.trnsy(var6x.rotation - 90.0F, var7x.x, var7x.y);
                                                   appendLog(
                                                      "#   weapon="
                                                         + var7x.name
                                                         + " xy=(" + var7x.x + "," + var7x.y + ")"
                                                         + " mountOff=(" + (float)Math.round(wdx * 100.0F) / 100.0F + ","
                                                         + (float)Math.round(wdy * 100.0F) / 100.0F + ")"
                                                         + " regionSize="
                                                         + var8x
                                                         + " mountRot="
                                                         + (float)Math.round(var6x.rotation * 10.0F) / 10.0F
                                                         + " baseRot="
                                                         + (float)Math.round(var7x.baseRotation * 10.0F) / 10.0F
                                                         + " effAngle="
                                                         + (float)Math.round((var6x.rotation + var7x.baseRotation) * 10.0F) / 10.0F
                                                         + " wRotate="
                                                         + var7x.rotate
                                                         + " mRotate="
                                                         + var6x.rotate
                                                         + " uRot="
                                                         + (float)Math.round(var2xx.rotation * 10.0F) / 10.0F
                                                   );
                                                }
                                             }
                                          }
                                       }

                                       appendLog("# dumpunit 单位数: " + var0xx);
                                    } catch (Throwable var9x) {
                                       appendLog("# dumpunit 异常: " + var9x);
                                    }
                                 }
                              );
                        } else if (var8.equals("placeblock")) {
                           int[] var73 = new int[]{-1, -1};
                           String[] var81 = new String[]{null};
                           Core.app
                              .post(
                                 () -> {
                                    try {
                                       String var3 = var9;
                                       String var4 = null;
                                       int var5 = var9.indexOf(64);
                                       if (var5 >= 0) {
                                          var3 = var9.substring(0, var5).trim();
                                          var4 = var9.substring(var5 + 1).trim();
                                       }

                                       Block var6x = Vars.content.block(var3);
                                       if (var6x == null) {
                                          appendLog("# placeblock 未找到: " + var3);
                                          return;
                                       }

                                       int var7x;
                                       int var8x;
                                       if (var4 != null) {
                                          String[] var25 = var4.split(",", 2);
                                          var7x = Integer.parseInt(var25[0].trim());
                                          var8x = Integer.parseInt(var25[1].trim());
                                       } else {
                                          int var9x = (int)(Vars.player.x / 8.0F);
                                          int var10x = (int)(Vars.player.y / 8.0F);
                                          int var11x = -1;
                                          int var12x = -1;
                                          int var13x = 2;

                                          for (int var14x = 0; var14x < Vars.world.width() && var11x < 0; var14x++) {
                                             for (int var15 = 0; var15 < Vars.world.height() && var11x < 0; var15++) {
                                                Tile var16 = Vars.world.tile(var14x, var15);
                                                if (var16 != null && var16.block() != null && var16.block().name.contains("core") && var16.isCenter()) {
                                                   var11x = var14x;
                                                   var12x = var15;
                                                   var13x = Math.max(2, var16.block().size / 2 + 1);
                                                }
                                             }
                                          }

                                          if (var11x >= 0) {
                                             appendLog("# placeblock 核心定位: (" + var11x + "," + var12x + ") 半径" + var13x);
                                          }

                                          var7x = var9x;
                                          var8x = var10x;
                                          int var27 = (var6x.size - 1) / 2;
                                          byte var28 = -1;

                                          for (int var29 = 1; var29 <= 30 && var28 < 0; var29++) {
                                             for (int var17 = -var29; var17 <= var29 && var28 < 0; var17++) {
                                                for (int var18 = -var29; var18 <= var29 && var28 < 0; var18++) {
                                                   if (Math.max(Math.abs(var17), Math.abs(var18)) == var29
                                                      && (var11x < 0 || Math.abs(var9x + var17 - var11x) > var13x || Math.abs(var10x + var18 - var12x) > var13x)
                                                      )
                                                    {
                                                      boolean var19 = true;

                                                      for (int var20 = -var27; var20 <= var27 && var19; var20++) {
                                                         for (int var21 = -var27; var21 <= var27 && var19; var21++) {
                                                            Tile var22 = Vars.world.tile(var9x + var17 + var20, var10x + var18 + var21);
                                                            if (var22 == null
                                                               || var22.block() == null
                                                               || !var22.block().name.equals("air")
                                                               || !var22.isCenter()
                                                               || var22.solid()
                                                               || var11x >= 0
                                                                  && Math.abs(var9x + var17 + var20 - var11x) <= var13x
                                                                  && Math.abs(var10x + var18 + var21 - var12x) <= var13x
                                                               || var22.floor() == null
                                                               || var22.floor().name.contains("deep-water")
                                                               || var22.floor().name.contains("water")
                                                               || !var6x.canPlaceOn(var22, Team.sharded, 0)) {
                                                               var19 = false;
                                                            }
                                                         }
                                                      }

                                                      if (var19) {
                                                         try {
                                                            BuildPlan var30 = new BuildPlan(var9x + var17, var10x + var18, 0, var6x);
                                                            if (var30.placeable(Team.sharded)) {
                                                               var7x = var9x + var17;
                                                               var8x = var10x + var18;
                                                               var28 = 1;
                                                            }
                                                         } catch (Throwable var23) {
                                                            appendLog("# placeblock 规则校验异常: " + var23);
                                                         }
                                                      }
                                                   }
                                                }
                                             }
                                          }

                                          appendLog(
                                             "# placeblock 自动选点: 玩家("
                                                + var9x
                                                + ","
                                                + var10x
                                                + ") -> ("
                                                + var7x
                                                + ","
                                                + var8x
                                                + ") 碰撞箱"
                                                + var6x.size
                                                + "x"
                                                + var6x.size
                                          );
                                       }

                                       Tile var26 = Vars.world.tile(var7x, var8x);
                                       if (var26 == null) {
                                          appendLog("# placeblock 越界: " + var7x + "," + var8x);
                                          return;
                                       }

                                       var26.setBlock(var6x, Team.sharded, 0);
                                       var73[0] = var7x;
                                       var73[1] = var8x;
                                       var81[0] = var3;
                                       appendLog("# placeblock 落地 OK（规则已预判允许）: " + var3 + " @ " + var7x + "," + var8x);
                                    } catch (Throwable var24) {
                                       appendLog("# placeblock 异常: " + var24);
                                    }
                                 }
                              );

                           try {
                              Thread.sleep(1500L);
                           } catch (Exception var42) {
                           }

                           Core.app
                              .post(
                                 () -> {
                                    try {
                                       if (var73[0] < 0) {
                                          appendLog("# placeblock 校验跳过（未完成选点）");
                                          return;
                                       }

                                       Tile var2xx = Vars.world.tile(var73[0], var73[1]);
                                       String var3 = var2xx != null && var2xx.block() != null ? var2xx.block().name : "null";
                                       appendLog(
                                          "# placeblock 校验: 目标("
                                             + var73[0]
                                             + ","
                                             + var73[1]
                                             + ") 现为 "
                                             + var3
                                             + (var81[0] != null && var3.equals(var81[0]) ? " => 放置成功" : " => 未放置（世界规则拒绝）")
                                       );
                                    } catch (Throwable var4) {
                                       appendLog("# placeblock 校验异常: " + var4);
                                    }
                                 }
                              );
                        } else if (var8.equals("shot")) {
                           Core.app.post(() -> takeShot(var9));
                        }
                     }
                  }

                  try {
                     var0.delete();
                  } catch (Throwable var41) {
                  }

                  try {
                     if (var0.exists()) {
                        Fi var54 = Vars.modDirectory.child(".spt_ui_done.txt");

                        try {
                           var0.moveTo(var54);
                        } catch (Throwable var39) {
                        }

                        try {
                           var54.delete();
                        } catch (Throwable var38) {
                        }
                     }
                  } catch (Throwable var40) {
                  }

                  appendLog("# SPT probe done @ " + new Date());
               } catch (Throwable var50) {
                  appendLog("# SPT 探针异常: " + var50);

                  try {
                     var0.delete();
                  } catch (Throwable var37) {
                  }

                  try {
                     if (var0.exists()) {
                        Fi var2x = Vars.modDirectory.child(".spt_ui_done.txt");

                        try {
                           var0.moveTo(var2x);
                        } catch (Throwable var35) {
                        }

                        try {
                           var2x.delete();
                        } catch (Throwable var34) {
                        }
                     }
                  } catch (Throwable var36) {
                  }
               } finally {
                  navConsumed = false;
               }
            }
         )
         .start();
   }

   static KeyCode keyCodeOf(String var0) {
      String var1 = var0.trim().toLowerCase();
      switch (var1) {
         case "esc":
         case "escape":
            return KeyCode.escape;
         case "enter":
            return KeyCode.enter;
         case "space":
            return KeyCode.space;
         case "b":
            return KeyCode.b;
         case "v":
            return KeyCode.v;
         default:
            try {
               return KeyCode.valueOf(var1);
            } catch (Exception var5) {
               return KeyCode.enter;
            }
      }
   }

   static void appendLog(String var0) {
      try {
         Files.writeString(DUMP.toPath(), var0 + "\n", StandardCharsets.UTF_8, StandardOpenOption.APPEND, StandardOpenOption.CREATE);
      } catch (Exception var2) {
      }
   }

   static void waitForText(String var0, float var1) {
      long var2 = System.currentTimeMillis() + (long)(var1 * 1000.0F);
      boolean var4 = false;
      boolean[] var5 = new boolean[]{false};
      Object var6 = new Object();

      while (System.currentTimeMillis() < var2) {
         synchronized (var6) {
            Core.app.post(() -> {
               try {
                  boolean var3 = textExists(var0);
                  synchronized (var6) {
                     var5[0] = var3;
                     var6.notifyAll();
                  }
               } catch (Throwable var9) {
                  synchronized (var6) {
                     var5[0] = false;
                     var6.notifyAll();
                  }
               }
            });

            try {
               var6.wait(250L);
            } catch (Exception var10) {
            }
         }

         if (var5[0]) {
            var4 = true;
            break;
         }
      }

      appendLog(var4 ? "# waitFor OK: " + var0 : "# waitFor 超时(未出现): " + var0);
   }

   static boolean textExists(String var0) {
      try {
         Element[] var1 = new Element[]{null};
         ArrayList<Element> var2 = new ArrayList<>();
         collectDialogs(Core.scene.root, var2);

         for (Element var4 : var2) {
            var1[0] = null;
            walk(var4, var2x -> {
               if (var2x.visible && elementText(var2x).contains(var0)) {
                  var1[0] = var2x;
               }
            });
            if (var1[0] != null) {
               return true;
            }
         }

         var1[0] = null;
         walk(Core.scene.root, var2x -> {
            if (var2x.visible && elementText(var2x).contains(var0)) {
               var1[0] = var2x;
            }
         });
         return var1[0] != null;
      } catch (Throwable var5) {
         return false;
      }
   }

   static void typeInto(String var0, String var1) {
      Element[] var2 = new Element[]{null};
      ArrayList<Element> var3 = new ArrayList<>();
      collectDialogs(Core.scene.root, var3);

      for (Element var5 : var3) {
         walk(var5, var2x -> {
            if (var2x instanceof TextField && var2x.visible && ((TextField)var2x).getText().startsWith(var0)) {
               var2[0] = var2x;
            }
         });
      }

      if (var2[0] == null) {
         appendLog("# type 未找到 TextField 前缀: " + var0);
      } else {
         ((TextField)var2[0]).setText(var1);
         appendLog("# type OK: '" + var0 + "' -> '" + var1 + "'");
      }
   }

   static void dragRing(int var0, float var1, float var2) {
      ArrayList<Element> var3 = new ArrayList<>();
      ArrayList<Element> var4 = new ArrayList<>();
      collectDialogs(Core.scene.root, var4);

      for (Element var6 : var4) {
         walk(var6, var1x -> {
            if (var1x instanceof TextButton && var1x.visible && var1x.getWidth() == 40.0F && var1x.getHeight() == 40.0F && elementText(var1x).isEmpty()) {
               var3.add(var1x);
            }
         });
      }

      if (var0 >= var3.size()) {
         appendLog("# drag 圆环不足 idx=" + var0 + " 实际=" + var3.size());
      } else {
         Element var7 = (Element)var3.get(var0);
         Vec2 var8 = var7.localToStageCoordinates(new Vec2(20.0F, 20.0F));
         Core.scene.touchDown((int)var8.x, (int)var8.y, 0, KeyCode.mouseLeft);
         Core.scene.touchDragged((int)(var8.x + var1), (int)(var8.y + var2), 0);
         Core.scene.touchUp((int)(var8.x + var1), (int)(var8.y + var2), 0, KeyCode.mouseLeft);
         appendLog(
            "# drag OK: ring#" + var0 + " @(" + Math.round(var8.x) + "," + Math.round(var8.y) + ") -> +(" + Math.round(var1) + "," + Math.round(var2) + ")"
         );
      }
   }

   static void dragArrow(int var0, float var1, float var2) {
      ArrayList<Element> var3 = new ArrayList<>();
      ArrayList<Element> var4 = new ArrayList<>();
      collectDialogs(Core.scene.root, var4);

      for (Element var6 : var4) {
         walk(
            var6,
            var1x -> {
               if (var1x instanceof TextButton
                  && var1x.visible
                  && var1x.getWidth() == 64.0F
                  && var1x.getHeight() == 64.0F
                  && "▲▼◀▶".contains(elementText(var1x))) {
                  var3.add(var1x);
               }
            }
         );
      }

      if (var0 >= var3.size()) {
         appendLog("# dragarrow 箭头不足 idx=" + var0 + " 实际=" + var3.size());
      } else {
         Element var7 = (Element)var3.get(var0);
         Vec2 var8 = var7.localToStageCoordinates(new Vec2(32.0F, 32.0F));
         Core.scene.touchDown((int)var8.x, (int)var8.y, 0, KeyCode.mouseLeft);
         Core.scene.touchDragged((int)(var8.x + var1), (int)(var8.y + var2), 0);
         Core.scene.touchUp((int)(var8.x + var1), (int)(var8.y + var2), 0, KeyCode.mouseLeft);
         appendLog(
            "# dragarrow OK: "
               + elementText(var7)
               + " #"
               + var0
               + " @("
               + Math.round(var8.x)
               + ","
               + Math.round(var8.y)
               + ") -> +("
               + Math.round(var1)
               + ","
               + Math.round(var2)
               + ")"
         );
      }
   }

   static void dragRect(int var0, float var1, float var2) {
      ArrayList<Element> var3 = new ArrayList<>();
      ArrayList<Element> var4 = new ArrayList<>();
      collectDialogs(Core.scene.root, var4);

      for (Element var6 : var4) {
         walk(var6, var1x -> {
            if (var1x instanceof TextButton && var1x.visible && var1x.getWidth() == 30.0F && var1x.getHeight() == 30.0F && elementText(var1x).isEmpty()) {
               var3.add(var1x);
            }
         });
      }

      if (var0 >= var3.size()) {
         appendLog("# dragrect 矩形不足 idx=" + var0 + " 实际=" + var3.size());
      } else {
         Element var9 = (Element)var3.get(var0);
         Vec2 var10 = var9.localToStageCoordinates(new Vec2(15.0F, 15.0F));
         Core.scene.touchDown((int)var10.x, (int)var10.y, 0, KeyCode.mouseLeft);
         byte var7 = 10;

         for (int var8 = 1; var8 <= var7; var8++) {
            Core.scene.touchDragged((int)(var10.x + var1 * (float)var8 / (float)var7), (int)(var10.y + var2 * (float)var8 / (float)var7), 0);
         }

         Core.scene.touchUp((int)(var10.x + var1), (int)(var10.y + var2), 0, KeyCode.mouseLeft);
         appendLog(
            "# dragrect OK: rect#"
               + var0
               + " @("
               + Math.round(var10.x)
               + ","
               + Math.round(var10.y)
               + ") -> +("
               + Math.round(var1)
               + ","
               + Math.round(var2)
               + ") 分段="
               + var7
         );
      }
   }

   static void dragArc(float var0, float var1) {
      Element[] var2 = new Element[]{null};
      ArrayList<Element> var3 = new ArrayList<>();
      collectDialogs(Core.scene.root, var3);

      for (Element var5 : var3) {
         walk(var5, var1x -> {
            if (var1x.visible && var1x.getClass().getName().contains("ArcActor")) {
               var2[0] = var1x;
            }
         });
      }

      if (var2[0] == null) {
         appendLog("# dragarc 未找到 ArcActor");
      } else {
         Element var8 = var2[0];
         Vec2 var9 = var8.localToStageCoordinates(new Vec2(136.6F, 136.6F));
         Core.scene.touchDown((int)var9.x, (int)var9.y, 0, KeyCode.mouseLeft);
         byte var6 = 10;

         for (int var7 = 1; var7 <= var6; var7++) {
            Core.scene.touchDragged((int)(var9.x + var0 * (float)var7 / (float)var6), (int)(var9.y + var1 * (float)var7 / (float)var6), 0);
         }

         Core.scene.touchUp((int)(var9.x + var0), (int)(var9.y + var1), 0, KeyCode.mouseLeft);
         appendLog(
            "# dragarc OK: 弧45° @(" + Math.round(var9.x) + "," + Math.round(var9.y) + ") -> +(" + Math.round(var0) + "," + Math.round(var1) + ") 分段=" + var6
         );
      }
   }

   static void takeShot(String var0) {
      try {
         int var1 = Core.graphics.getWidth();
         int var2 = Core.graphics.getHeight();
         ByteBuffer var3 = ByteBuffer.allocateDirect(var1 * var2 * 4);
         Core.graphics.getGL20().glReadPixels(0, 0, var1, var2, 6408, 5121, var3);
         Pixmap var4 = new Pixmap(var1, var2);
         var3.rewind();
         byte[] var5 = new byte[var1 * 4];

         for (int var6 = 0; var6 < var2; var6++) {
            var3.position((var2 - 1 - var6) * var1 * 4);
            var3.get(var5);
            var4.getPixels().position(var6 * var1 * 4);
            var4.getPixels().put(var5);
         }

         var4.getPixels().position(0);
         File var8 = new File(System.getProperty("user.home"), "Desktop/框架/spt_shots");
         if (!var8.exists()) {
            var8.mkdirs();
         }

         PixmapIO.writePng(new Fi(new File(var8, var0)), var4);
         appendLog("# shot OK: " + var0 + " " + var1 + "x" + var2);
      } catch (Throwable var7) {
         appendLog("# shot 异常: " + var7);
      }
   }

   private static void sleepMs(String var0) {
      try {
         Thread.sleep((long)(Float.parseFloat(var0) * 1000.0F));
      } catch (Exception var2) {
      }
   }

   static void openUi(String var0, String var1) {
      String var2 = "";

      try {
         if (var1.isEmpty()) {
            return;
         }

         if (var0.contains("ammo") || var0.contains("weapon")) {
            closeDialogsByTitle("武器配置", "弹药配置", "单发弹药");
            Path var17 = Paths.get(var1);
            if (!Files.exists(var17)) {
               Vars.ui.showInfoToast("SPT 探针: 文件不存在 " + var1, 3.0F);
               return;
            }

            AmmoEditorUI.edit(var17, null, "weapons", null);
            var2 = "# open OK: AmmoEditorUI " + var1;
         } else if (var0.contains("paint")) {
            String[] var16 = var1.split("\\|", 2);
            String var18 = var16[0].trim();
            String var19 = var16.length > 1 ? var16[1].trim() : "";
            PaintUI.editSprite(var18, var19, null, () -> {
            });
            var2 = "# open OK: PaintUI.editSprite base=" + var18 + " sub=" + var19;
         } else if (!var0.contains("content")) {
            Vars.ui.showInfoToast("SPT 探针: 未知界面 " + var0, 3.0F);
         } else {
            String[] var15 = var1.split("\\|", 2);
            String var4 = var15[0].trim().replace('\\', '/');
            String var5 = var15.length > 1 ? var15[1].trim() : "content/blocks";
            ModManager.load();
            ModState var6 = null;
            String var7 = var4.toLowerCase();

            for (ModState var9 : ModManager.list()) {
               String var10 = ModManager.projectRoot(var9).toString().replace('\\', '/').toLowerCase();
               if (var10.endsWith(var7)) {
                  var6 = var9;
                  break;
               }
            }

            if (var6 == null) {
               var2 = "# SPT open content 未找到工程: " + var4;
            } else {
               ModFolder var20 = null;

               for (ModFolder var12 : ModMaker.folders()) {
                  if (var12.subDir().equals(var5)) {
                     var20 = var12;
                     break;
                  }
               }

               if (var20 == null) {
                  var2 = "# SPT open content 未找到文件夹: " + var5;
               } else {
                  ContentUI.show(var20, var6);
                  var2 = "# open OK: ContentUI " + var5 + " mod=" + var4;
               }
            }
         }

         if (!var2.isEmpty()) {
            Files.writeString(DUMP.toPath(), var2 + "\n", StandardCharsets.UTF_8, StandardOpenOption.APPEND, StandardOpenOption.CREATE);
         }
      } catch (Throwable var14) {
         Throwable var3 = var14;

         try {
            Files.writeString(
               DUMP.toPath(), "# SPT openUi 异常(" + var0 + "): " + var3 + "\n", StandardCharsets.UTF_8, StandardOpenOption.APPEND, StandardOpenOption.CREATE
            );
         } catch (Exception var13) {
         }
      }
   }

   static void closeDialogsByTitle(String... var0) {
      ArrayList<Element> var1 = new ArrayList<>();
      collectDialogs(Core.scene.root, var1);

      for (Element var3 : var1) {
         if (var3 instanceof Dialog && var3.visible) {
            Dialog var4 = (Dialog)var3;

            for (String var8 : var0) {
               if (var4.title != null && var4.title.getText().toString().contains(var8)) {
                  var4.hide();
                  break;
               }
            }
         }
      }
   }

   static void clickButton(String var0) {
      try {
         Element var1 = findText(Core.scene.root, var0);
         if (var1 == null) {
            appendLog("# SPT click 未找到: " + var0);
            Vars.ui.showInfoToast("SPT 探针: 未找到按钮 " + var0, 3.0F);
            return;
         }

         Object var2 = var1;

         while (var2 != null && !(var2 instanceof Button)) {
            var2 = ((Element)var2).parent;
         }

         Element var3 = (Element)(var2 != null ? var2 : var1);
         Vec2 var4 = var3.localToStageCoordinates(new Vec2(var3.getWidth() / 2.0F, var3.getHeight() / 2.0F));
         int var5 = Core.graphics.getHeight() - (int)var4.y;
         appendLog(
            "# SPT click OK: "
               + var1.getClass().getSimpleName()
               + "→"
               + var3.getClass().getSimpleName()
               + " 「"
               + var0
               + "」 @("
               + (int)var4.x
               + ","
               + var5
               + ")"
         );
         Seq var6 = var3.getListeners();
         InputEvent var7 = new InputEvent();
         boolean var8 = false;

         for (int var9 = 0; var9 < var6.size; var9++) {
            EventListener var10 = (EventListener)var6.get(var9);
            if (var10 instanceof ClickListener) {
               try {
                  ((ClickListener)var10).clicked(var7, var3.getWidth() / 2.0F, var3.getHeight() / 2.0F);
               } catch (Throwable var12) {
               }

               var8 = true;
            }
         }

         if (!var8) {
            Core.scene.touchDown((int)var4.x, var5, 0, KeyCode.mouseLeft);
            Core.scene.touchUp((int)var4.x, var5, 0, KeyCode.mouseLeft);
            appendLog("# SPT click 兜底输入管线: " + var0);
         }
      } catch (Throwable var13) {
         appendLog("# SPT click 异常: " + var13);
      }
   }

   static void toggleButton(String var0) {
      try {
         Element var1 = findText(Core.scene.root, var0);
         if (var1 == null) {
            appendLog("# SPT toggle 未找到: " + var0);
            return;
         }

         Object var2 = var1;

         while (var2 != null && !(var2 instanceof Button)) {
            var2 = ((Element)var2).parent;
         }

         Button var3 = (Button)var2;
         Vec2 var4 = var3.localToStageCoordinates(new Vec2(var3.getWidth() / 2.0F, var3.getHeight() / 2.0F));
         Core.scene.touchDown((int)var4.x, (int)var4.y, 0, KeyCode.mouseLeft);
         Core.scene.touchUp((int)var4.x, (int)var4.y, 0, KeyCode.mouseLeft);
         boolean var5 = var3.isChecked();
         if (!var5) {
            var3.setChecked(true);
         }

         appendLog("# SPT toggle OK: 「" + var0 + "」 checked=" + var3.isChecked() + " 输入管线翻转=" + var5);
      } catch (Throwable var6) {
         appendLog("# SPT toggle 异常: " + var6);
      }
   }

   static Element findText(Element var0, String var1) {
      Element[] var2 = new Element[]{null};
      ArrayList<Element> var3 = new ArrayList<>();
      collectDialogs(var0, var3);

      for (Element var5 : var3) {
         var2[0] = null;
         walk(var5, var2x -> {
            if (var2x.visible && var1.equals(elementText(var2x))) {
               var2[0] = var2x;
            }
         });
         if (var2[0] != null) {
            return var2[0];
         }
      }

      var2[0] = null;
      walk(var0, var2x -> {
         if (var2x.visible && var1.equals(elementText(var2x))) {
            var2[0] = var2x;
         }
      });
      return var2[0];
   }

   static void collectDialogs(Element var0, List<Element> var1) {
      try {
         if (var0 instanceof Dialog) {
            var1.add(var0);
            return;
         }
      } catch (Throwable var7) {
      }

      if (var0 instanceof Group) {
         ArrayList<Element> var2 = new ArrayList<>();
         int[] var3 = new int[]{0};

         try {
            ((Group)var0).forEach(var2x -> {
               if (var3[0]++ < 30000) {
                  var2.add(var2x);
               }
            });
         } catch (Throwable var6) {
         }

         for (Element var5 : var2) {
            collectDialogs(var5, var1);
         }
      }
   }

   static void walk(Element var0, Cons<Element> var1) {
      try {
         var1.get(var0);
      } catch (Throwable var7) {
      }

      if (var0 instanceof Group && !(var0 instanceof ScrollPane)) {
         ArrayList<Element> var2 = new ArrayList<>();
         int[] var3 = new int[]{0};

         try {
            ((Group)var0).forEach(var2x -> {
               if (var3[0]++ < 50000) {
                  var2.add(var2x);
               }
            });
         } catch (Throwable var6) {
         }

         for (Element var5 : var2) {
            walk(var5, var1);
         }
      }
   }

   static void dumpScene() {
      try {
         StringBuilder var0 = new StringBuilder();
         var0.append("# ==== SPT dump ").append(++dumpCount).append(" @ ").append(new Date()).append(" ====\n");
         var0.append("# screen ").append(Core.graphics.getWidth()).append("x").append(Core.graphics.getHeight()).append("\n");
         ArrayList<Element> var1 = new ArrayList<>();
         collectDialogs(Core.scene.root, var1);
         StringBuilder var2 = new StringBuilder("# buttons:");

         for (Element var4 : var1) {
            walk(var4, var1x -> {
               String var2x = elementText(var1x);
               if (!var2x.isEmpty() && (var1x instanceof TextButton || var1x instanceof Label)) {
                  var2.append(" ").append(var2x).append(';');
               }
            });
         }

         var0.append(var2.length() > 9 ? var2.toString() : "# buttons: (无)\n").append("\n");
         int var7 = 0;
         if (var1.isEmpty()) {
            var7 = dumpNode(Core.scene.root, 0, var0, var7, 300);
         } else {
            for (Element var5 : var1) {
               var0.append("# dialog ").append(var5.getClass().getSimpleName()).append("\n");
               var7 = dumpNode(var5, 0, var0, var7, 60000);
            }
         }

         Files.writeString(DUMP.toPath(), var0.toString(), StandardCharsets.UTF_8, StandardOpenOption.APPEND, StandardOpenOption.CREATE);
         Vars.ui.showInfoToast("SPT 探针完成: " + DUMP.getAbsolutePath(), 3.0F);
      } catch (Throwable var6) {
         appendLog("# SPT dump 异常: " + var6);
      }
   }

   static int dumpNode(Element var0, int var1, StringBuilder var2, int var3, int var4) {
      if (var0 != null && var3 <= var4) {
         String var5 = var0.getClass().getSimpleName();

         for (int var6 = 0; var6 < var1; var6++) {
            var2.append("  ");
         }

         var2.append(var5)
            .append(" |x=")
            .append(Math.round(var0.x))
            .append(" y=")
            .append(Math.round(var0.y))
            .append(" w=")
            .append(Math.round(var0.getWidth()))
            .append(" h=")
            .append(Math.round(var0.getHeight()))
            .append(" vis=")
            .append(var0.visible)
            .append(" touch=")
            .append(var0.touchable)
            .append(" rot=")
            .append(Math.round(var0.rotation * 10.0F) / 10.0F);
         if (var0 instanceof Button) {
            var2.append(" chk=").append(((Button)var0).isChecked());
         }

         if (var0 instanceof Slider) {
            var2.append(" slid=").append(((Slider)var0).getValue());
         }

         String var9 = elementText(var0);
         if (!var9.isEmpty()) {
            String var7 = var9.length() > 48 ? var9.substring(0, 48) + "…" : var9;
            var2.append(" |").append(var7);
         }

         var2.append("\n");
         var3++;
         if (var0 instanceof Group && var1 < 40) {
            int[] var10 = new int[]{var3};
            ((Group)var0).forEach(var4x -> var10[0] = dumpNode(var4x, var1 + 1, var2, var10[0], var4));
            var3 = var10[0];
         }

         return var3;
      } else {
         return var3;
      }
   }

   private static String elementText(Element var0) {
      try {
         if (var0 instanceof Label) {
            return ((Label)var0).getText().toString();
         }

         if (var0 instanceof TextButton) {
            return ((TextButton)var0).getText().toString();
         }

         if (var0 instanceof TextArea) {
            return ((TextArea)var0).getText();
         }

         if (var0 instanceof TextField) {
            return ((TextField)var0).getText();
         }
      } catch (Throwable var2) {
      }

      return "";
   }

   static void writeAppend(String var0) {
      try {
         Files.writeString(DUMP.toPath(), var0, StandardCharsets.UTF_8, StandardOpenOption.APPEND, StandardOpenOption.CREATE);
      } catch (Exception var2) {
      }
   }

   static String modOf(Content var0) {
      try {
         if (var0.minfo != null && var0.minfo.mod != null && var0.minfo.mod.name != null) {
            return var0.minfo.mod.name;
         }
      } catch (Throwable var2) {
      }

      return "(原版)";
   }

   static void dumpContent() {
      StringBuilder var0 = new StringBuilder();
      var0.append("# ==== SPT content @ ").append(new Date()).append(" ====\n");
      int var1 = 0;

      try {
         for (Block var3 : Vars.content.blocks()) {
            String var4 = modOf(var3);
            if (!var4.equals("(原版)")) {
               var1++;
            }

            var0.append("block|").append(var3.name).append("|").append(var4).append("\n");
         }

         for (UnitType var11 : Vars.content.units()) {
            String var16 = modOf(var11);
            if (!var16.equals("(原版)")) {
               var1++;
            }

            var0.append("unit|").append(var11.name).append("|").append(var16).append("\n");
         }

         for (Item var12 : Vars.content.items()) {
            String var17 = modOf(var12);
            if (!var17.equals("(原版)")) {
               var1++;
            }

            var0.append("item|").append(var12.name).append("|").append(var17).append("\n");
         }

         for (Liquid var13 : Vars.content.liquids()) {
            String var18 = modOf(var13);
            if (!var18.equals("(原版)")) {
               var1++;
            }

            var0.append("liquid|").append(var13.name).append("|").append(var18).append("\n");
         }

         for (StatusEffect var14 : Vars.content.statusEffects()) {
            String var19 = modOf(var14);
            if (!var19.equals("(原版)")) {
               var1++;
            }

            var0.append("status|").append(var14.name).append("|").append(var19).append("\n");
         }

         for (Weather var15 : Vars.content.weathers()) {
            String var20 = modOf(var15);
            if (!var20.equals("(原版)")) {
               var1++;
            }

            var0.append("weather|").append(var15.name).append("|").append(var20).append("\n");
         }

         var0.append("# mod 内容数: ").append(var1).append("\n");
      } catch (Throwable var5) {
         var0.append("# content 异常: ").append(var5).append("\n");
      }

      writeAppend(var0.toString());
   }

   static void dumpWorld() {
      StringBuilder var0 = new StringBuilder();
      var0.append("# ==== SPT world @ ").append(new Date()).append(" ====\n");
      int var1 = 0;
      int var2 = 0;

      try {
         World var3 = Vars.world;
         int var4;
         int var5;
         if (Vars.state.isPlaying() && Vars.player != null) {
            var4 = (int)(Vars.player.x / 8.0F);
            var5 = (int)(Vars.player.y / 8.0F);
         } else {
            var4 = var3.width() / 2;
            var5 = var3.height() / 2;
         }

         var0.append("# size ").append(var3.width()).append("x").append(var3.height()).append("  center ").append(var4).append(",").append(var5).append("\n");
         var0.append("# mod 方块:\n");

         for (int var6 = 0; var6 < var3.width() && var1 < 200; var6++) {
            for (int var7 = 0; var7 < var3.height() && var1 < 200; var7++) {
               Tile var8 = var3.tile(var6, var7);
               if (var8 != null) {
                  Block var9 = var8.block();
                  if (var9 != null && var9.name != null && !var9.name.isEmpty() && !var9.name.equals("air") && !modOf(var9).equals("(原版)")) {
                     var0.append(var6).append(",").append(var7).append(" ").append(var9.name).append("\n");
                     var1++;
                  }
               }
            }
         }

         var0.append("# mod 方块数: ").append(var1).append("\n");
         var0.append("# 玩家附近:\n");

         for (int var11 = var4 - 60; var11 <= var4 + 60 && var2 < 80; var11++) {
            for (int var12 = var5 - 60; var12 <= var5 + 60 && var2 < 80; var12++) {
               if (var11 >= 0 && var12 >= 0 && var11 < var3.width() && var12 < var3.height()) {
                  Tile var13 = var3.tile(var11, var12);
                  if (var13 != null) {
                     Block var14 = var13.block();
                     if (var14 != null && var14.name != null && !var14.name.isEmpty() && !var14.name.equals("air")) {
                        var0.append(var11).append(",").append(var12).append(" ").append(var14.name).append("(").append(modOf(var14)).append(")\n");
                        var2++;
                     }
                  }
               }
            }
         }

         var0.append("# 附近非空: ").append(var2).append("\n");
      } catch (Throwable var10) {
         var0.append("# world 异常: ").append(var10).append("\n");
      }

      writeAppend(var0.toString());
   }

   static void dumpState() {
      StringBuilder var0 = new StringBuilder();
      var0.append("# ==== SPT state @ ").append(new Date()).append(" ====\n");

      try {
         Rules var1 = Vars.state.rules;
         var0.append("rules: infiniteResources=")
            .append(var1.infiniteResources)
            .append("; buildSpeed=")
            .append(var1.buildSpeedMultiplier)
            .append("; buildCost=")
            .append(var1.buildCostMultiplier)
            .append("; placeRangeCheck=")
            .append(var1.placeRangeCheck)
            .append("; enemyCoreBuildRadius=")
            .append(var1.enemyCoreBuildRadius)
            .append("; defaultTeam=")
            .append(var1.defaultTeam)
            .append("\n");
         if (Vars.state.isPlaying()) {
            InputHandler var2 = Vars.control.input;
            var0.append("state=playing\n");
            var0.append("block=").append(var2.block == null ? "null" : var2.block.name).append("\n");
            if (var2 instanceof DesktopInput) {
               var0.append("mode=").append(((DesktopInput)var2).mode).append("\n");
            }

            var0.append("commandMode=").append(var2.commandMode).append("\n");
            var0.append("player=").append(Vars.player == null ? "null" : Math.round(Vars.player.x) + "," + Math.round(Vars.player.y)).append("\n");
         } else {
            var0.append("state=").append(Vars.state.isMenu() ? "menu" : "other").append("\n");
         }
      } catch (Throwable var3) {
         var0.append("# state 异常: ").append(var3).append("\n");
      }

      writeAppend(var0.toString());
   }

   static void snapshotState() {
      StringBuilder var0 = new StringBuilder("# SPT snapshot: ");

      try {
         if (Vars.state.isPlaying()) {
            var0.append("game=playing; player=").append(Vars.player == null ? "-" : Math.round(Vars.player.x) + "," + Math.round(Vars.player.y));
            InputHandler var1 = Vars.control.input;
            var0.append("; block=").append(var1.block == null ? "-" : var1.block.name);
         } else {
            var0.append("game=").append(Vars.state.isMenu() ? "menu" : "other");
         }

         ArrayList<Element> var8 = new ArrayList<>();
         collectDialogs(Core.scene.root, var8);
         if (!var8.isEmpty()) {
            Element var2 = (Element)var8.get(var8.size() - 1);
            var0.append("; dlg=").append(var2.getClass().getSimpleName());
         } else {
            var0.append("; dlg=-");
         }

         Element[] var9 = new Element[]{null};
         walk(Core.scene.root, var1x -> {
            if (var9[0] == null && var1x.visible && var1x instanceof TextButton && !elementText(var1x).isEmpty()) {
               var9[0] = var1x;
            }
         });
         var0.append("; btn=").append(var9[0] == null ? "-" : elementText(var9[0]).replace(";", " "));
         if (Vars.state.isPlaying() && Vars.world != null) {
            int[] var3 = new int[]{0};

            for (int var4 = 0; var4 < Vars.world.width(); var4++) {
               for (int var5 = 0; var5 < Vars.world.height(); var5++) {
                  Tile var6 = Vars.world.tile(var4, var5);
                  if (var6 != null && var6.block() != null && !modOf(var6.block()).equals("(原版)")) {
                     var3[0]++;
                  }
               }
            }

            var0.append("; worldMod=").append(var3[0]);
         }
      } catch (Throwable var7) {
         var0.append(" ERR=").append(var7);
      }

      appendLog(var0.toString());
   }
}
