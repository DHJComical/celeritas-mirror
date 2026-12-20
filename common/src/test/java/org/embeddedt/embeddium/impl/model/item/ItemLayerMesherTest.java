package org.embeddedt.embeddium.impl.model.item;

import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Random;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assertions.fail;

class ItemLayerMesherTest {
    /**
     * A layer drawn as rows of text, one string array per frame; '#' is opaque.
     */
    private record Texels(String[][] frames) implements ItemLayerMesher.LayerTexels {
        static Texels of(String... rows) {
            return new Texels(new String[][] { rows });
        }

        @Override
        public int width() {
            return this.frames[0][0].length();
        }

        @Override
        public int height() {
            return this.frames[0].length;
        }

        @Override
        public int frameCount() {
            return this.frames.length;
        }

        @Override
        public boolean isOpaque(int frame, int x, int y) {
            return this.frames[frame][y].charAt(x) == '#';
        }

        boolean isOpaqueInAnyFrame(int x, int y) {
            if (x < 0 || y < 0 || x >= this.width() || y >= this.height()) {
                return false;
            }
            for (int f = 0; f < this.frames.length; f++) {
                if (this.isOpaque(f, x, y)) {
                    return true;
                }
            }
            return false;
        }

        /**
         * This layer stretched to the given size, which must be a multiple of its own.
         */
        Texels scaledTo(int width, int height) {
            int scaleX = width / this.width(), scaleY = height / this.height();
            String[][] frames = new String[this.frames.length][height];
            for (int f = 0; f < frames.length; f++) {
                for (int y = 0; y < height; y++) {
                    StringBuilder row = new StringBuilder();
                    for (int x = 0; x < width; x++) {
                        row.append(this.frames[f][y / scaleY].charAt(x / scaleX));
                    }
                    frames[f][y] = row.toString();
                }
            }
            return new Texels(frames);
        }
    }

    @Test
    void singleTexel() {
        List<ItemLayerMesher.LayerMesh> meshes = check(List.of(Texels.of("#")));
        assertEquals(1, meshes.get(0).pieces().size());
        assertEquals(4, meshes.get(0).sideFaces().size());
    }

    @Test
    void outlineTexelsAreSeparate() {
        List<ItemLayerMesher.LayerMesh> meshes = check(List.of(Texels.of(
                "....",
                ".##.",
                ".##.",
                "....")));
        assertEquals(4, meshes.get(0).pieces().size());
        assertEquals(8, meshes.get(0).sideFaces().size());
    }

    @Test
    void interiorIsMerged() {
        List<ItemLayerMesher.LayerMesh> meshes = check(List.of(Texels.of(
                "########",
                "########",
                "########",
                "########",
                "########",
                "########",
                "########",
                "########")));
        // 28 texels around the outline, plus the 6x6 interior in far fewer pieces than its 36 texels.
        int pieces = meshes.get(0).pieces().size();
        assertTrue(pieces > 28 && pieces < 28 + 36, "pieces: " + pieces);
    }

    @Test
    void shapes() {
        check(List.of(Texels.of(
                "#####",
                "#...#",
                "#.#.#",
                "#...#",
                "#####")));
        check(List.of(Texels.of(
                "#...",
                ".#..",
                "..#.",
                "...#")));
        check(List.of(Texels.of(
                "##..",
                "##..",
                "..##",
                "..##")));
        check(List.of(Texels.of(
                "...##",
                "..###",
                ".###.",
                "###..",
                "##...")));
    }

    @Test
    void pinch() {
        check(List.of(Texels.of(
                "#.",
                ".#")));
        check(List.of(Texels.of(
                ".#",
                "#.")));
    }

    @Test
    void crossingLayers() {
        check(List.of(
                Texels.of(
                        ".....",
                        ".....",
                        "#####",
                        ".....",
                        "....."),
                Texels.of(
                        "..#..",
                        "..#..",
                        "..#..",
                        "..#..",
                        "..#..")));
    }

    @Test
    void layersOfDifferentSizes() {
        List<ItemLayerMesher.LayerMesh> meshes = check(List.of(Texels.of("##", "#."), Texels.of("..#", ".##", "###")));
        for (ItemLayerMesher.LayerMesh mesh : meshes) {
            assertEquals(6, mesh.width());
            assertEquals(6, mesh.height());
        }
        check(List.of(
                Texels.of(
                        "####",
                        "####",
                        "####",
                        "####"),
                Texels.of(
                        "........",
                        "...##...",
                        "..####..",
                        ".######.",
                        ".######.",
                        "..####..",
                        "...##...",
                        "........")));
    }

    @Test
    void animatedFrames() {
        check(List.of(new Texels(new String[][] {
                { "###.", "#...", "....", "...." },
                { ".###", "..##", "...#", "...." }
        })));
    }

    @Test
    void randomMasks() {
        Random random = new Random(1234);
        for (int i = 0; i < 400; i++) {
            int width = 1 + random.nextInt(9), height = 1 + random.nextInt(9);
            int layerCount = 1 + random.nextInt(3);
            boolean mixedSizes = random.nextInt(4) == 0;
            List<Texels> layers = new ArrayList<>();
            for (int l = 0; l < layerCount; l++) {
                if (mixedSizes) {
                    width = 1 + random.nextInt(6);
                    height = 1 + random.nextInt(6);
                }
                int frameCount = random.nextInt(4) == 0 ? 2 : 1;
                double density = 0.2 + random.nextDouble() * 0.7;
                String[][] frames = new String[frameCount][height];
                for (int f = 0; f < frameCount; f++) {
                    for (int y = 0; y < height; y++) {
                        StringBuilder row = new StringBuilder();
                        for (int x = 0; x < width; x++) {
                            row.append(random.nextDouble() < density ? '#' : '.');
                        }
                        frames[f][y] = row.toString();
                    }
                }
                layers.add(new Texels(frames));
            }
            check(layers);
        }
    }

    private static List<ItemLayerMesher.LayerMesh> check(List<Texels> layers) {
        List<ItemLayerMesher.LayerMesh> meshes = ItemLayerMesher.build(layers);
        assertEquals(layers.size(), meshes.size());
        int width = meshes.get(0).width(), height = meshes.get(0).height();
        List<Texels> scaled = new ArrayList<>();
        for (int l = 0; l < layers.size(); l++) {
            assertEquals(width, meshes.get(l).width(), "layers must share a grid");
            assertEquals(height, meshes.get(l).height(), "layers must share a grid");
            assertEquals(0, width % layers.get(l).width(), "grid must be a multiple of every layer");
            assertEquals(0, height % layers.get(l).height(), "grid must be a multiple of every layer");
            scaled.add(layers.get(l).scaledTo(width, height));
            checkLayer(scaled.get(l), width / layers.get(l).width(), height / layers.get(l).height(), meshes.get(l));
        }
        for (int a = 0; a < layers.size(); a++) {
            for (int b = 0; b < layers.size(); b++) {
                if (a != b) {
                    checkSharedPieces(scaled.get(a), meshes.get(a), meshes.get(b));
                }
            }
        }
        return meshes;
    }

    private static long orient(int ax, int ay, int bx, int by, int cx, int cy) {
        return (long) (bx - ax) * (cy - ay) - (long) (by - ay) * (cx - ax);
    }

    /**
     * Checks one layer's mesh against the layer stretched to the grid, whose texels are scaleX by scaleY grid cells.
     */
    private static void checkLayer(Texels layer, int scaleX, int scaleY, ItemLayerMesher.LayerMesh mesh) {
        int width = layer.width(), height = layer.height();

        // Winding, and corners on the texture.
        for (ItemLayerMesher.Piece piece : mesh.pieces()) {
            int[] x = new int[4], y = new int[4];
            for (int c = 0; c < 4; c++) {
                x[c] = piece.x(c);
                y[c] = piece.y(c);
            }
            for (int c = 0; c < 4; c++) {
                assertTrue(x[c] >= 0 && x[c] <= width && y[c] >= 0 && y[c] <= height, "corner outside the texture");
            }
            assertTrue(orient(x[0], y[0], x[1], y[1], x[2], y[2]) > 0, "first three corners must wind positively");
            boolean triangle = x[2] == x[3] && y[2] == y[3];
            if (!triangle) {
                for (int c = 0; c < 4; c++) {
                    assertTrue(orient(x[c], y[c], x[(c + 1) % 4], y[(c + 1) % 4], x[(c + 2) % 4], y[(c + 2) % 4]) > 0,
                            "quads must be strictly convex");
                }
            }
        }

        // Coverage: sample points inside every texel are covered once by the pieces if opaque, otherwise not at all.
        // The offsets differ per axis so that no sample lies on a piece's diagonal edge.
        double[] xOffsets = { 0.1371, 0.5113, 0.8937 };
        double[] yOffsets = { 0.2719, 0.6431, 0.9583 };
        for (int ty = 0; ty < height; ty++) {
            for (int tx = 0; tx < width; tx++) {
                for (double ox : xOffsets) {
                    for (double oy : yOffsets) {
                        int count = 0;
                        for (ItemLayerMesher.Piece piece : mesh.pieces()) {
                            if (contains(piece, tx + ox, ty + oy)) count++;
                        }
                        assertEquals(layer.isOpaqueInAnyFrame(tx, ty) ? 1 : 0, count, "coverage of texel " + tx + "," + ty);
                    }
                }
            }
        }

        // No vertex lies in the middle of a piece edge or a side face.
        Set<Long> points = new HashSet<>();
        List<int[]> segments = new ArrayList<>();
        Set<Long> pieceEdges = new HashSet<>();
        for (ItemLayerMesher.Piece piece : mesh.pieces()) {
            for (int c = 0; c < 4; c++) {
                int n = (c + 1) % 4;
                points.add(point(piece.x(c), piece.y(c)));
                if (piece.x(c) != piece.x(n) || piece.y(c) != piece.y(n)) {
                    segments.add(new int[] { piece.x(c), piece.y(c), piece.x(n), piece.y(n) });
                    pieceEdges.add(edge(piece.x(c), piece.y(c), piece.x(n), piece.y(n)));
                }
            }
        }
        for (ItemLayerMesher.SideFace face : mesh.sideFaces()) {
            points.add(point(face.x0(), face.y0()));
            points.add(point(face.x1(), face.y1()));
            segments.add(new int[] { face.x0(), face.y0(), face.x1(), face.y1() });
        }
        for (int[] s : segments) {
            for (long p : points) {
                int px = (int) (p >> 32), py = (int) p;
                if ((px == s[0] && py == s[1]) || (px == s[2] && py == s[3])) continue;
                if (orient(s[0], s[1], s[2], s[3], px, py) == 0
                        && px >= Math.min(s[0], s[2]) && px <= Math.max(s[0], s[2])
                        && py >= Math.min(s[1], s[3]) && py <= Math.max(s[1], s[3])) {
                    fail("T-junction at " + px + "," + py);
                }
            }
        }

        // UVs. A piece within one texel of the layer keeps its UVs strictly inside that texel. Any other piece maps the
        // texture exactly, and none of its corners touches a transparent cell, so it can't reach the outline.
        for (ItemLayerMesher.Piece piece : mesh.pieces()) {
            int minX = Integer.MAX_VALUE, minY = Integer.MAX_VALUE, maxX = Integer.MIN_VALUE, maxY = Integer.MIN_VALUE;
            for (int c = 0; c < 4; c++) {
                minX = Math.min(minX, piece.x(c));
                minY = Math.min(minY, piece.y(c));
                maxX = Math.max(maxX, piece.x(c));
                maxY = Math.max(maxY, piece.y(c));
            }
            int texelX = minX / scaleX, texelY = minY / scaleY;
            if (maxX <= (texelX + 1) * scaleX && maxY <= (texelY + 1) * scaleY) {
                for (int c = 0; c < 4; c++) {
                    assertStrictlyInsideTexel(piece.u(c), piece.v(c), texelX, texelY, scaleX, scaleY, "piece UV");
                }
            } else {
                for (int c = 0; c < 4; c++) {
                    assertEquals(piece.x(c), piece.u(c), "a piece spanning several texels must map exactly");
                    assertEquals(piece.y(c), piece.v(c), "a piece spanning several texels must map exactly");
                    for (int ty = piece.y(c) - 1; ty <= piece.y(c); ty++) {
                        for (int tx = piece.x(c) - 1; tx <= piece.x(c); tx++) {
                            assertTrue(layer.isOpaqueInAnyFrame(tx, ty),
                                    "a piece spanning several texels touches the outline at " + piece.x(c) + "," + piece.y(c));
                        }
                    }
                }
            }
        }

        // Side faces: each is a piece edge, faces outwards, and has the layer's texels on its right.
        for (ItemLayerMesher.SideFace face : mesh.sideFaces()) {
            assertTrue(pieceEdges.contains(edge(face.x0(), face.y0(), face.x1(), face.y1())), "side face is not a piece edge");
            int wx = Integer.signum(face.x1() - face.x0()), wy = Integer.signum(face.y1() - face.y0());
            assertEquals(face.dx(), wy, "facing");
            assertEquals(face.dy(), -wx, "facing");
            // The texel just inside the first step of the face.
            int insideX = face.x0() + (wx < 0 ? -1 : 0) + (face.dx() < 0 ? 0 : face.dx() > 0 ? -1 : 0);
            int insideY = face.y0() + (wy < 0 ? -1 : 0) + (face.dy() < 0 ? 0 : face.dy() > 0 ? -1 : 0);
            assertTrue(layer.isOpaqueInAnyFrame(insideX, insideY), "side face must have the layer's texels on its right");
            // Its UVs stay strictly inside the layer's texel it runs along.
            for (int c = 0; c < 4; c++) {
                assertStrictlyInsideTexel(face.u(c), face.v(c), insideX / scaleX, insideY / scaleY, scaleX, scaleY, "side face UV");
            }
        }
    }

    private static void checkSharedPieces(Texels under, ItemLayerMesher.LayerMesh underMesh, ItemLayerMesher.LayerMesh overMesh) {
        Set<String> underPieces = new HashSet<>();
        for (ItemLayerMesher.Piece piece : underMesh.pieces()) {
            underPieces.add(key(piece));
        }
        for (ItemLayerMesher.Piece piece : overMesh.pieces()) {
            double cx = 0, cy = 0;
            int n = piece.x(2) == piece.x(3) && piece.y(2) == piece.y(3) ? 3 : 4;
            for (int c = 0; c < n; c++) {
                cx += piece.x(c) / (double) n;
                cy += piece.y(c) / (double) n;
            }
            if (under.isOpaqueInAnyFrame((int) Math.floor(cx), (int) Math.floor(cy))) {
                assertTrue(underPieces.contains(key(piece)), "overlapping layers must share pieces");
            }
        }
    }

    private static void assertStrictlyInsideTexel(float u, float v, int texelX, int texelY, int scaleX, int scaleY, String what) {
        assertTrue(u > texelX * scaleX && u < (texelX + 1) * scaleX && v > texelY * scaleY && v < (texelY + 1) * scaleY,
                what + " " + u + "," + v + " is not strictly inside texel " + texelX + "," + texelY);
    }

    private static String key(ItemLayerMesher.Piece piece) {
        StringBuilder key = new StringBuilder();
        for (int c = 0; c < 4; c++) {
            key.append(piece.x(c)).append(',').append(piece.y(c)).append(';');
        }
        return key.toString();
    }

    private static boolean contains(ItemLayerMesher.Piece piece, double px, double py) {
        int n = piece.x(2) == piece.x(3) && piece.y(2) == piece.y(3) ? 3 : 4;
        for (int c = 0; c < n; c++) {
            int a = c, b = (c + 1) % n;
            double cross = (piece.x(b) - piece.x(a)) * (py - piece.y(a)) - (piece.y(b) - piece.y(a)) * (px - piece.x(a));
            if (cross <= 0) return false;
        }
        return true;
    }

    private static long point(int x, int y) {
        return ((long) x << 32) | (y & 0xFFFFFFFFL);
    }

    private static long edge(int ax, int ay, int bx, int by) {
        long a = point(ax, ay), b = point(bx, by);
        return Math.min(a, b) * 31 + Math.max(a, b);
    }
}
