import javax.imageio.ImageIO;
import java.awt.*;
import java.awt.image.BufferedImage;
import java.io.File;

public class GenerateTextures {
    public static void main(String[] args) throws Exception {
        File outDir = new File("resourcepack/assets/pycraft/textures/item");
        outDir.mkdirs();

        // Palette: retro beige/slate computer casing
        Color caseBase   = new Color(186, 182, 168);
        Color caseLight  = new Color(212, 208, 194);
        Color caseDark   = new Color(138, 134, 122);
        Color caseShadow = new Color(92, 90, 82);
        Color screenOff  = new Color(24, 28, 30);
        Color screenOn   = new Color(16, 42, 24);
        Color phosphor   = new Color(56, 224, 108);
        Color ledOff     = new Color(110, 32, 32);
        Color ledOn      = new Color(64, 240, 96);
        Color slotDark   = new Color(40, 40, 44);

        // 1. computer_case.png (sides/top/bottom)
        BufferedImage caseImg = new BufferedImage(16, 16, BufferedImage.TYPE_INT_ARGB);
        fillBevel(caseImg, caseBase, caseLight, caseDark);
        // subtle vent lines
        for (int x = 4; x <= 11; x++) {
            caseImg.setRGB(x, 12, caseShadow.getRGB());
            caseImg.setRGB(x, 14, caseShadow.getRGB());
        }
        ImageIO.write(caseImg, "png", new File(outDir, "computer_case.png"));

        // 2. computer_back.png
        BufferedImage backImg = new BufferedImage(16, 16, BufferedImage.TYPE_INT_ARGB);
        fillBevel(backImg, caseBase, caseLight, caseDark);
        for (int y = 3; y <= 9; y += 2) {
            for (int x = 3; x <= 12; x++) {
                backImg.setRGB(x, y, caseShadow.getRGB());
            }
        }
        // power & serial ports
        fillRect(backImg, 3, 12, 3, 2, slotDark);
        fillRect(backImg, 8, 12, 5, 2, slotDark);
        ImageIO.write(backImg, "png", new File(outDir, "computer_back.png"));

        // 3. computer_front_off.png
        BufferedImage frontOff = new BufferedImage(16, 16, BufferedImage.TYPE_INT_ARGB);
        fillBevel(frontOff, caseBase, caseLight, caseDark);
        // recessed bezel
        fillRect(frontOff, 2, 2, 12, 9, caseShadow);
        // screen
        fillRect(frontOff, 3, 3, 10, 7, screenOff);
        // floppy slot + power LED
        fillRect(frontOff, 3, 13, 6, 1, slotDark);
        frontOff.setRGB(12, 13, ledOff.getRGB());
        ImageIO.write(frontOff, "png", new File(outDir, "computer_front_off.png"));

        // 4. computer_front_on.png
        BufferedImage frontOn = new BufferedImage(16, 16, BufferedImage.TYPE_INT_ARGB);
        fillBevel(frontOn, caseBase, caseLight, caseDark);
        fillRect(frontOn, 2, 2, 12, 9, caseShadow);
        fillRect(frontOn, 3, 3, 10, 7, screenOn);
        // little phosphor prompt "> _"
        frontOn.setRGB(4, 4, phosphor.getRGB());
        frontOn.setRGB(5, 5, phosphor.getRGB());
        frontOn.setRGB(4, 6, phosphor.getRGB());
        frontOn.setRGB(7, 6, phosphor.getRGB());
        frontOn.setRGB(8, 6, phosphor.getRGB());
        // floppy slot + glowing green LED
        fillRect(frontOn, 3, 13, 6, 1, slotDark);
        frontOn.setRGB(12, 13, ledOn.getRGB());
        ImageIO.write(frontOn, "png", new File(outDir, "computer_front_on.png"));

        // --- Turtle Textures (golden/amber robotics chassis) ---
        Color tBase   = new Color(214, 174, 72);
        Color tLight  = new Color(242, 208, 108);
        Color tDark   = new Color(156, 122, 42);
        Color tShadow = new Color(72, 62, 40);

        BufferedImage tFront = new BufferedImage(16, 16, BufferedImage.TYPE_INT_ARGB);
        fillBevel(tFront, tBase, tLight, tDark);
        fillRect(tFront, 2, 2, 12, 9, tShadow);
        fillRect(tFront, 3, 3, 10, 7, screenOn);
        tFront.setRGB(5, 5, phosphor.getRGB());
        tFront.setRGB(10, 5, phosphor.getRGB());
        fillRect(tFront, 4, 13, 8, 1, slotDark);
        ImageIO.write(tFront, "png", new File(outDir, "turtle_front.png"));

        BufferedImage tSide = new BufferedImage(16, 16, BufferedImage.TYPE_INT_ARGB);
        fillBevel(tSide, tBase, tLight, tDark);
        fillRect(tSide, 3, 4, 10, 6, tShadow);
        fillRect(tSide, 4, 5, 8, 4, caseDark);
        ImageIO.write(tSide, "png", new File(outDir, "turtle_side.png"));

        BufferedImage tBack = new BufferedImage(16, 16, BufferedImage.TYPE_INT_ARGB);
        fillBevel(tBack, tBase, tLight, tDark);
        fillRect(tBack, 3, 3, 10, 10, tShadow);
        fillRect(tBack, 4, 4, 8, 8, caseBase);
        ImageIO.write(tBack, "png", new File(outDir, "turtle_back.png"));

        BufferedImage tTop = new BufferedImage(16, 16, BufferedImage.TYPE_INT_ARGB);
        fillBevel(tTop, tBase, tLight, tDark);
        fillRect(tTop, 5, 5, 6, 6, tShadow);
        ImageIO.write(tTop, "png", new File(outDir, "turtle_top.png"));

        // --- Floppy Disk Texture (16x16 retro blue 3.5" disk) ---
        BufferedImage floppy = new BufferedImage(16, 16, BufferedImage.TYPE_INT_ARGB);
        Color diskBlue  = new Color(46, 98, 184);
        Color diskDark  = new Color(28, 62, 128);
        Color metal     = new Color(196, 202, 210);
        Color labelBg   = new Color(238, 236, 224);
        Color labelLine = new Color(160, 164, 172);
        fillRect(floppy, 2, 2, 12, 12, diskBlue);
        // bevel + notched corner
        floppy.setRGB(13, 2, 0);
        for (int x = 2; x <= 12; x++) floppy.setRGB(x, 13, diskDark.getRGB());
        for (int y = 2; y <= 13; y++) floppy.setRGB(2, y, diskDark.getRGB());
        // metal shutter at top
        fillRect(floppy, 5, 2, 6, 4, metal);
        fillRect(floppy, 9, 3, 1, 2, diskDark);
        // white paper label at bottom
        fillRect(floppy, 4, 8, 8, 5, labelBg);
        fillRect(floppy, 5, 9, 6, 1, labelLine);
        fillRect(floppy, 5, 11, 4, 1, labelLine);
        ImageIO.write(floppy, "png", new File(outDir, "floppy_disk.png"));

        System.out.println("Generated PyCraft Computer + Turtle + Floppy textures in " + outDir.getPath());
    }

    private static void fillBevel(BufferedImage img, Color base, Color light, Color dark) {
        fillRect(img, 0, 0, 16, 16, base);
        for (int i = 0; i < 16; i++) {
            img.setRGB(i, 0, light.getRGB());
            img.setRGB(0, i, light.getRGB());
            img.setRGB(i, 15, dark.getRGB());
            img.setRGB(15, i, dark.getRGB());
        }
    }

    private static void fillRect(BufferedImage img, int x, int y, int w, int h, Color c) {
        int rgb = c.getRGB();
        for (int dy = 0; dy < h; dy++) {
            for (int dx = 0; dx < w; dx++) {
                img.setRGB(x + dx, y + dy, rgb);
            }
        }
    }
}
