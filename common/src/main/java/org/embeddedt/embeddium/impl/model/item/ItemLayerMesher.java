package org.embeddedt.embeddium.impl.model.item;

import it.unimi.dsi.fastutil.ints.Int2IntOpenHashMap;
import it.unimi.dsi.fastutil.ints.IntArrayList;
import it.unimi.dsi.fastutil.longs.LongArrayFIFOQueue;
import it.unimi.dsi.fastutil.longs.LongOpenHashSet;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

/**
 * Meshes the layers of a generated item model (a sprite extruded one texel deep) so that the mesh is watertight
 * (MC-73186): the front and back faces cover only the opaque texels, and every vertex on their outline is also a
 * vertex of the side faces, so each seam is an edge shared by two triangles and the rasterizer can't leave pixels
 * uncovered there.
 * <p>
 * Side faces run along maximal straight stretches of each layer's outline. The front face is triangulated from the
 * side faces' corners alone, and neighbouring triangles are paired into quads where that is safe. All layers share one
 * triangulation, so where they overlap they get identical pieces, their depths match exactly, and an overlay layer
 * can't lose the depth test against the layer under it.
 * <p>
 * Everything is in the texel space of a grid whose size is the least common multiple of the layers' sizes, so that
 * every layer's texels are whole grid cells: x grows to the right and y grows downwards, cell (x, y) spans the corners
 * (x, y) to (x + 1, y + 1), and UVs are in grid cells too.
 */
public final class ItemLayerMesher {
    // Keeps each side face's UVs inside the texel row or column it belongs to.
    private static final float SIDE_UV_INSET = 0.1F;

    // Float steps (of 1.0) by which outline UVs are pulled into the opaque texels. It covers the rounding of the vertex
    // UV and of its interpolation, which is all that can carry a sample across the outline: the rasterizer only
    // interpolates within the triangle it draws.
    private static final int OUTLINE_UV_INSET_ULPS = 8;

    private ItemLayerMesher() {
    }

    /**
     * One layer's sprite. The caller decides which pixels count as opaque.
     */
    public interface LayerTexels {
        int width();

        int height();

        int frameCount();

        boolean isOpaque(int frame, int x, int y);

        /**
         * How far UVs at the outline are pulled towards the opaque texels, in texels of this layer, so that rounding
         * can't sample the transparent texel next to the outline. The inset bends texel boundaries by up to this much,
         * so it should be no larger than needed; see {@link #outlineInset}.
         */
        float outlineInset();
    }

    /**
     * The outline inset for a layer of the given size drawn over a sprite spanning the given UV ranges of its atlas,
     * which is just above float rounding of the atlas UVs.
     */
    public static float outlineInset(int width, int height, float uSpan, float vSpan) {
        float texelsPerUv = Math.max(width / Math.abs(uSpan), height / Math.abs(vSpan));
        return OUTLINE_UV_INSET_ULPS * Math.ulp(1.0F) * texelsPerUv;
    }

    /**
     * A piece of a layer's front face. Its corners are texel corners, ordered so that {@code (x1 - x0) * (y2 - y0) -
     * (y1 - y0) * (x2 - x0) > 0}; that is the front face's winding, and the back face uses the corners in reverse.
     * A triangle repeats its last corner. Each corner has its own UV.
     */
    public static final class Piece {
        private final int[] x;
        private final int[] y;
        private final float[] u;
        private final float[] v;

        private Piece(int[] x, int[] y, float[] u, float[] v) {
            this.x = x;
            this.y = y;
            this.u = u;
            this.v = v;
        }

        public int x(int corner) {
            return this.x[corner];
        }

        public int y(int corner) {
            return this.y[corner];
        }

        public float u(int corner) {
            return this.u[corner];
        }

        public float v(int corner) {
            return this.v[corner];
        }
    }

    /**
     * A side face along the outline from texel corner (x0, y0) to (x1, y1), facing (dx, dy). The ends are ordered so
     * that the layer's texels lie to the right when walking from the first to the second as seen in texture space,
     * so that the quad (first end at the back, second end at the back, second end at the front, first end at the
     * front) faces outwards. UVs are given for those four corners, in that order.
     */
    public static final class SideFace {
        private final int x0;
        private final int y0;
        private final int x1;
        private final int y1;
        private final int dx;
        private final int dy;
        private final float[] u;
        private final float[] v;

        private SideFace(int x0, int y0, int x1, int y1, int dx, int dy, float[] u, float[] v) {
            this.x0 = x0;
            this.y0 = y0;
            this.x1 = x1;
            this.y1 = y1;
            this.dx = dx;
            this.dy = dy;
            this.u = u;
            this.v = v;
        }

        public int x0() {
            return this.x0;
        }

        public int y0() {
            return this.y0;
        }

        public int x1() {
            return this.x1;
        }

        public int y1() {
            return this.y1;
        }

        public int dx() {
            return this.dx;
        }

        public int dy() {
            return this.dy;
        }

        public float u(int corner) {
            return this.u[corner];
        }

        public float v(int corner) {
            return this.v[corner];
        }
    }

    /**
     * A layer's mesh, on a grid of the given size.
     */
    public record LayerMesh(int width, int height, List<Piece> pieces, List<SideFace> sideFaces) {
    }

    /**
     * Builds one mesh per layer, in the order given.
     */
    public static List<LayerMesh> build(List<? extends LayerTexels> layers) {
        if (layers.isEmpty()) {
            return List.of();
        }
        int width = 1, height = 1;
        for (LayerTexels layer : layers) {
            width = lcm(width, layer.width());
            height = lcm(height, layer.height());
        }
        List<Layer> gridLayers = new ArrayList<>(layers.size());
        for (LayerTexels layer : layers) {
            gridLayers.add(new Layer(layer, width, height));
        }
        return buildLayers(gridLayers);
    }

    private static int lcm(int a, int b) {
        int x = a, y = b;
        while (y != 0) {
            int t = x % y;
            x = y;
            y = t;
        }
        return a / x * b;
    }

    /**
     * A layer's opacity, read once per frame, and its side faces, on the grid. The side faces are found once the
     * opacity is known, so they are complete when the constructor returns.
     */
    private static final class Layer {
        final int width;
        final int height;
        // Grid cells per texel of the layer.
        final int scaleX;
        final int scaleY;
        // The layer's outline inset, in grid cells along each axis.
        final float insetX;
        final float insetY;
        // Bit sets over the texels: opaque in any frame, and whether the texel's edge on the side given by the
        // index (up, down, left, right) is on the outline in any frame.
        final long[] opaque;
        final long[][] exposed = new long[4][];
        // Six ints per side face: x0, y0, x1, y1, dx, dy, with x0 <= x1 and y0 <= y1.
        final IntArrayList sideFaces;

        Layer(LayerTexels texels, int width, int height) {
            this.width = width;
            this.height = height;
            int texelWidth = texels.width(), texelHeight = texels.height();
            this.scaleX = width / texelWidth;
            this.scaleY = height / texelHeight;
            this.insetX = texels.outlineInset() * this.scaleX;
            this.insetY = texels.outlineInset() * this.scaleY;
            // Sized for an outline as long as the texture's border, which covers most sprites.
            this.sideFaces = new IntArrayList(6 * 2 * (width + height));

            // Opacity and outline at the layer's own resolution, then scaled up to the grid.
            int texelWords = words(texelWidth * texelHeight);
            long[] opaque = new long[texelWords];
            long[][] exposed = new long[4][texelWords];
            long[] frame = new long[texelWords];
            for (int f = 0; f < texels.frameCount(); f++) {
                Arrays.fill(frame, 0);
                for (int y = 0; y < texelHeight; y++) {
                    for (int x = 0; x < texelWidth; x++) {
                        if (texels.isOpaque(f, x, y)) {
                            set(frame, x + y * texelWidth);
                        }
                    }
                }
                for (int y = 0; y < texelHeight; y++) {
                    for (int x = 0; x < texelWidth; x++) {
                        int i = x + y * texelWidth;
                        if (!get(frame, i)) {
                            continue;
                        }
                        set(opaque, i);
                        if (y == 0 || !get(frame, i - texelWidth)) set(exposed[0], i);
                        if (y == texelHeight - 1 || !get(frame, i + texelWidth)) set(exposed[1], i);
                        if (x == 0 || !get(frame, i - 1)) set(exposed[2], i);
                        if (x == texelWidth - 1 || !get(frame, i + 1)) set(exposed[3], i);
                    }
                }
            }

            int words = words(width * height);
            this.opaque = new long[words];
            for (int side = 0; side < 4; side++) {
                this.exposed[side] = new long[words];
            }
            for (int y = 0; y < height; y++) {
                int ty = y / this.scaleY;
                boolean top = y % this.scaleY == 0, bottom = y % this.scaleY == this.scaleY - 1;
                for (int x = 0; x < width; x++) {
                    int t = x / this.scaleX + ty * texelWidth;
                    if (!get(opaque, t)) {
                        continue;
                    }
                    int i = x + y * width;
                    set(this.opaque, i);
                    if (top && get(exposed[0], t)) set(this.exposed[0], i);
                    if (bottom && get(exposed[1], t)) set(this.exposed[1], i);
                    if (x % this.scaleX == 0 && get(exposed[2], t)) set(this.exposed[2], i);
                    if (x % this.scaleX == this.scaleX - 1 && get(exposed[3], t)) set(this.exposed[3], i);
                }
            }
            this.findSideFaces();
        }

        boolean isOpaque(int x, int y) {
            return x >= 0 && y >= 0 && x < this.width && y < this.height && get(this.opaque, x + y * this.width);
        }

        /**
         * Finds the side faces, merging exposed texel edges that continue each other in a straight line and face the
         * same way.
         */
        private void findSideFaces() {
            // Horizontal side faces: on the line above row y (dy = -1) or below it (dy = 1).
            for (int dy = -1; dy <= 1; dy += 2) {
                long[] exposed = this.exposed[dy < 0 ? 0 : 1];
                for (int y = 0; y < this.height; y++) {
                    int line = dy < 0 ? y : y + 1;
                    int start = -1;
                    for (int x = 0; x <= this.width; x++) {
                        boolean edge = x < this.width && get(exposed, x + y * this.width);
                        if (edge && start < 0) {
                            start = x;
                        } else if (!edge && start >= 0) {
                            addFace(this.sideFaces, start, line, x, line, 0, dy);
                            start = -1;
                        }
                    }
                }
            }
            // Vertical side faces: on the line left of column x (dx = -1) or right of it (dx = 1).
            for (int dx = -1; dx <= 1; dx += 2) {
                long[] exposed = this.exposed[dx < 0 ? 2 : 3];
                for (int x = 0; x < this.width; x++) {
                    int line = dx < 0 ? x : x + 1;
                    int start = -1;
                    for (int y = 0; y <= this.height; y++) {
                        boolean edge = y < this.height && get(exposed, x + y * this.width);
                        if (edge && start < 0) {
                            start = y;
                        } else if (!edge && start >= 0) {
                            addFace(this.sideFaces, line, start, line, y, dx, 0);
                            start = -1;
                        }
                    }
                }
            }
        }
    }

    private static int words(int bits) {
        return (bits + 63) >>> 6;
    }

    private static boolean get(long[] bits, int i) {
        return (bits[i >>> 6] & (1L << i)) != 0;
    }

    private static void set(long[] bits, int i) {
        bits[i >>> 6] |= 1L << i;
    }

    private static void addFace(IntArrayList faces, int x0, int y0, int x1, int y1, int dx, int dy) {
        faces.add(x0);
        faces.add(y0);
        faces.add(x1);
        faces.add(y1);
        faces.add(dx);
        faces.add(dy);
    }

    private static List<LayerMesh> buildLayers(List<Layer> layers) {
        int width = layers.get(0).width;
        int height = layers.get(0).height;
        int stride = width + 1;
        int corners = stride * (height + 1);

        // Texel corners that the triangulation must use: the ends of every side face, and the points where a side
        // face of one layer crosses or touches the middle of another's.
        long[] vertices = new long[words(corners)];
        long[] insideHorizontal = new long[vertices.length];
        long[] insideVertical = new long[vertices.length];
        long[] covered = new long[words(width * height)];
        for (Layer layer : layers) {
            for (int i = 0; i < covered.length; i++) {
                covered[i] |= layer.opaque[i];
            }
            IntArrayList faces = layer.sideFaces;
            for (int k = 0; k < faces.size(); k += 6) {
                int x0 = faces.getInt(k), y0 = faces.getInt(k + 1), x1 = faces.getInt(k + 2), y1 = faces.getInt(k + 3);
                set(vertices, x0 + y0 * stride);
                set(vertices, x1 + y1 * stride);
                if (y0 == y1) {
                    for (int x = x0 + 1; x < x1; x++) set(insideHorizontal, x + y0 * stride);
                } else {
                    for (int y = y0 + 1; y < y1; y++) set(insideVertical, x0 + y * stride);
                }
            }
        }
        for (int i = 0; i < vertices.length; i++) {
            vertices[i] |= insideHorizontal[i] & insideVertical[i];
        }

        // Split side faces at every vertex in their middle, so that no vertex lies inside a side face's edge.
        List<IntArrayList> splitFaces = new ArrayList<>();
        for (Layer layer : layers) {
            IntArrayList faces = layer.sideFaces;
            IntArrayList split = new IntArrayList(faces.size());
            for (int k = 0; k < faces.size(); k += 6) {
                int x0 = faces.getInt(k), y0 = faces.getInt(k + 1), x1 = faces.getInt(k + 2), y1 = faces.getInt(k + 3);
                int dx = faces.getInt(k + 4), dy = faces.getInt(k + 5);
                boolean horizontal = y0 == y1;
                int length = horizontal ? x1 - x0 : y1 - y0;
                int start = 0;
                for (int t = 1; t <= length; t++) {
                    if (t == length || get(vertices, horizontal ? (x0 + t) + y0 * stride : x0 + (y0 + t) * stride)) {
                        if (horizontal) {
                            addFace(split, x0 + start, y0, x0 + t, y0, dx, dy);
                        } else {
                            addFace(split, x0, y0 + start, x0, y0 + t, dx, dy);
                        }
                        start = t;
                    }
                }
            }
            splitFaces.add(split);
        }

        int constraintCount = 0;
        for (IntArrayList faces : splitFaces) {
            constraintCount += faces.size() / 6;
        }
        Triangulation triangulation = new Triangulation(width, height, vertices, constraintCount);
        for (IntArrayList faces : splitFaces) {
            for (int k = 0; k < faces.size(); k += 6) {
                triangulation.addConstraint(faces.getInt(k) + faces.getInt(k + 1) * stride, faces.getInt(k + 2) + faces.getInt(k + 3) * stride);
            }
        }
        // Ten ints per piece: four corners as x, y, then a texel the piece covers.
        IntArrayList pieces = triangulation.pieces(covered);

        List<LayerMesh> meshes = new ArrayList<>();
        for (int l = 0; l < layers.size(); l++) {
            Layer layer = layers.get(l);
            List<Piece> layerPieces = new ArrayList<>(pieces.size() / 10);
            for (int k = 0; k < pieces.size(); k += 10) {
                if (!layer.isOpaque(pieces.getInt(k + 8), pieces.getInt(k + 9))) {
                    continue;
                }
                int[] xs = new int[4], ys = new int[4];
                float[] us = new float[4], vs = new float[4];
                for (int c = 0; c < 4; c++) {
                    xs[c] = pieces.getInt(k + 2 * c);
                    ys[c] = pieces.getInt(k + 2 * c + 1);
                }
                for (int c = 0; c < 4; c++) {
                    setOutlineUv(layer, xs, ys, us, vs, c);
                }
                layerPieces.add(new Piece(xs, ys, us, vs));
            }

            IntArrayList faces = splitFaces.get(l);
            List<SideFace> sideFaces = new ArrayList<>(faces.size() / 6);
            for (int k = 0; k < faces.size(); k += 6) {
                sideFaces.add(createSideFace(layer, faces, k));
            }
            meshes.add(new LayerMesh(width, height, layerPieces, sideFaces));
        }
        return meshes;
    }

    /**
     * Sets corner c's UV to its texel corner, pulled towards the layer's opaque texels around it if it lies on the
     * outline. Where two opaque texels touch only at this corner, it is pulled into the one the piece covers; the
     * pieces in the other one share no edge with this piece, so their UVs there may differ.
     */
    private static void setOutlineUv(Layer layer, int[] xs, int[] ys, float[] us, float[] vs, int c) {
        int x = xs[c], y = ys[c];
        int dx = 0, dy = 0, count = 0;
        for (int ty = y - 1; ty <= y; ty++) {
            for (int tx = x - 1; tx <= x; tx++) {
                if (layer.isOpaque(tx, ty)) {
                    dx += tx == x ? 1 : -1;
                    dy += ty == y ? 1 : -1;
                    count++;
                }
            }
        }
        if (count == 2 && dx == 0 && dy == 0) {
            // Towards the piece's centroid, scaled by its corner count to stay in integers.
            boolean triangle = xs[2] == xs[3] && ys[2] == ys[3];
            int n = triangle ? 3 : 4, sumX = 0, sumY = 0;
            for (int i = 0; i < n; i++) {
                sumX += xs[i];
                sumY += ys[i];
            }
            dx = Integer.signum(sumX - n * x);
            dy = Integer.signum(sumY - n * y);
        }
        us[c] = x;
        vs[c] = y;
        if (count < 4) {
            us[c] += Integer.signum(dx) * layer.insetX;
            vs[c] += Integer.signum(dy) * layer.insetY;
        }
    }

    private static SideFace createSideFace(Layer layer, IntArrayList faces, int k) {
        int dx = faces.getInt(k + 4), dy = faces.getInt(k + 5);
        int ax = faces.getInt(k), ay = faces.getInt(k + 1), bx = faces.getInt(k + 2), by = faces.getInt(k + 3);
        // Walking direction that keeps the layer's texels on the right: (-dy, dx).
        boolean forward = (bx - ax) * -dy + (by - ay) * dx > 0;
        int x0 = forward ? ax : bx, y0 = forward ? ay : by;
        int x1 = forward ? bx : ax, y1 = forward ? by : ay;

        // Along the face, the ends are pulled inwards like the outline; across it, the UVs stay within the texel row
        // or column the face belongs to.
        float[] u = new float[4], v = new float[4];
        if (dy != 0) {
            int row = dy < 0 ? y0 : y0 - 1;
            float step = Math.signum(x1 - x0) * layer.insetX;
            float start = x0 + step, end = x1 - step;
            u[0] = start; u[1] = end; u[2] = end; u[3] = start;
            v[0] = v[1] = row + SIDE_UV_INSET;
            v[2] = v[3] = row + 1 - SIDE_UV_INSET;
        } else {
            int column = dx < 0 ? x0 : x0 - 1;
            float step = Math.signum(y1 - y0) * layer.insetY;
            float start = y0 + step, end = y1 - step;
            v[0] = start; v[1] = end; v[2] = end; v[3] = start;
            u[0] = u[1] = column + SIDE_UV_INSET;
            u[2] = u[3] = column + 1 - SIDE_UV_INSET;
        }
        return new SideFace(x0, y0, x1, y1, dx, dy, u, v);
    }

    /**
     * A constrained Delaunay triangulation of texel corners, covering the whole texture. Coordinates are small
     * integers, so every predicate is computed exactly.
     */
    private static final class Triangulation {
        private final int stride;
        // Vertex ids by texel corner index (x + y * stride), and each vertex's coordinates.
        private final Int2IntOpenHashMap ids;
        private final int[] xs;
        private final int[] ys;
        // Per triangle: its vertices, counter-clockwise in the sense of orient() > 0 (the first is -1 once the triangle
        // is removed), and the neighbour across each edge, where edge i runs from vertex i to vertex i + 1 (-1 on the
        // texture's border).
        private int[] vertices;
        private int[] neighbours;
        private int triangleCount;
        private final IntArrayList freeTriangles = new IntArrayList();
        // A triangle that has each vertex, to walk around the vertex from.
        private final int[] vertexTriangle;
        private final LongOpenHashSet constraints;
        private int lastTriangle;

        // Scratch space for insert().
        private int[] cavityStamp;
        private int stamp;
        private final IntArrayList cavity = new IntArrayList();
        private final IntArrayList boundary = new IntArrayList();
        private final IntArrayList created = new IntArrayList();
        private final int[] fanStartingAt;

        // Scratch space for addConstraint().
        private final LongArrayFIFOQueue crossing = new LongArrayFIFOQueue();

        Triangulation(int width, int height, long[] isVertex, int constraintCount) {
            this.stride = width + 1;
            this.constraints = new LongOpenHashSet(constraintCount);
            int topLeft = 0, topRight = width, bottomLeft = height * this.stride, bottomRight = width + height * this.stride;
            int count = 4;
            for (long word : isVertex) {
                count += Long.bitCount(word);
            }
            this.ids = new Int2IntOpenHashMap(count);
            this.ids.defaultReturnValue(-1);
            this.xs = new int[count];
            this.ys = new int[count];
            this.vertexTriangle = new int[count];
            this.fanStartingAt = new int[count];
            Arrays.fill(this.fanStartingAt, -1);
            // A triangulation of n points has fewer than 2n triangles.
            int capacity = 2 * count;
            this.vertices = new int[3 * capacity];
            this.neighbours = new int[3 * capacity];
            this.cavityStamp = new int[capacity];

            int lower = this.addTriangle(this.addVertex(topLeft), this.addVertex(bottomRight), this.addVertex(bottomLeft));
            int upper = this.addTriangle(this.vertexId(topLeft), this.addVertex(topRight), this.vertexId(bottomRight));
            this.link(lower, 0, upper, 2);
            this.lastTriangle = lower;
            for (int w = 0; w < isVertex.length; w++) {
                for (long bits = isVertex[w]; bits != 0; bits &= bits - 1) {
                    int p = (w << 6) + Long.numberOfTrailingZeros(bits);
                    if (this.vertexId(p) < 0) {
                        this.insert(this.addVertex(p));
                    }
                }
            }
        }

        private int addVertex(int corner) {
            int id = this.ids.size();
            this.ids.put(corner, id);
            this.xs[id] = corner % this.stride;
            this.ys[id] = corner / this.stride;
            return id;
        }

        private int vertexId(int corner) {
            return this.ids.get(corner);
        }

        private long orient(int a, int b, int c) {
            return (long) (this.xs[b] - this.xs[a]) * (this.ys[c] - this.ys[a]) - (long) (this.ys[b] - this.ys[a]) * (this.xs[c] - this.xs[a]);
        }

        // Positive if p lies inside the circumcircle of triangle t.
        private long inCircle(int t, int p) {
            int a = this.vertex(t, 0), b = this.vertex(t, 1), c = this.vertex(t, 2);
            long adx = this.xs[a] - this.xs[p], ady = this.ys[a] - this.ys[p];
            long bdx = this.xs[b] - this.xs[p], bdy = this.ys[b] - this.ys[p];
            long cdx = this.xs[c] - this.xs[p], cdy = this.ys[c] - this.ys[p];
            return (adx * adx + ady * ady) * (bdx * cdy - cdx * bdy)
                    + (bdx * bdx + bdy * bdy) * (cdx * ady - adx * cdy)
                    + (cdx * cdx + cdy * cdy) * (adx * bdy - bdx * ady);
        }

        private static long key(int a, int b) {
            return ((long) a << 32) | (b & 0xFFFFFFFFL);
        }

        private int vertex(int t, int i) {
            return this.vertices[3 * t + i % 3];
        }

        private int neighbour(int t, int i) {
            return this.neighbours[3 * t + i % 3];
        }

        private boolean isAlive(int t) {
            return this.vertices[3 * t] >= 0;
        }

        // The index of the edge of t that runs from a to b.
        private int edgeIndex(int t, int a, int b) {
            for (int i = 0; i < 3; i++) {
                if (this.vertex(t, i) == a && this.vertex(t, i + 1) == b) {
                    return i;
                }
            }
            throw new IllegalStateException();
        }

        private void link(int t, int i, int u, int j) {
            this.neighbours[3 * t + i] = u;
            if (u >= 0) {
                this.neighbours[3 * u + j] = t;
            }
        }

        private int addTriangle(int a, int b, int c) {
            int t = this.freeTriangles.isEmpty() ? this.triangleCount++ : this.freeTriangles.removeInt(this.freeTriangles.size() - 1);
            if (3 * t + 3 > this.vertices.length) {
                this.vertices = Arrays.copyOf(this.vertices, this.vertices.length * 2);
                this.neighbours = Arrays.copyOf(this.neighbours, this.neighbours.length * 2);
                this.cavityStamp = Arrays.copyOf(this.cavityStamp, this.cavityStamp.length * 2);
            }
            this.setTriangle(t, a, b, c);
            this.neighbours[3 * t] = this.neighbours[3 * t + 1] = this.neighbours[3 * t + 2] = -1;
            return t;
        }

        private void setTriangle(int t, int a, int b, int c) {
            this.vertices[3 * t] = a;
            this.vertices[3 * t + 1] = b;
            this.vertices[3 * t + 2] = c;
            this.vertexTriangle[a] = t;
            this.vertexTriangle[b] = t;
            this.vertexTriangle[c] = t;
        }

        /**
         * Finds a triangle that contains p, possibly on its edge, by walking from the last triangle created.
         */
        private int locate(int p) {
            int t = this.lastTriangle;
            walk:
            while (true) {
                for (int i = 0; i < 3; i++) {
                    if (this.orient(this.vertex(t, i), this.vertex(t, i + 1), p) < 0) {
                        t = this.neighbour(t, i);
                        continue walk;
                    }
                }
                return t;
            }
        }

        /**
         * Adds p by removing every triangle whose circumcircle contains it and connecting p to the hole's edges.
         */
        private void insert(int p) {
            int start = this.locate(p);
            this.stamp++;
            this.cavity.clear();
            this.cavity.add(start);
            this.cavityStamp[start] = this.stamp;
            for (int k = 0; k < this.cavity.size(); k++) {
                int t = this.cavity.getInt(k);
                for (int i = 0; i < 3; i++) {
                    int n = this.neighbour(t, i);
                    if (n >= 0 && this.cavityStamp[n] != this.stamp && this.inCircle(n, p) > 0) {
                        this.cavityStamp[n] = this.stamp;
                        this.cavity.add(n);
                    }
                }
            }

            // The hole's edges as (a, b, the triangle on the other side), each oriented as in its removed triangle.
            this.boundary.clear();
            for (int k = 0; k < this.cavity.size(); k++) {
                int t = this.cavity.getInt(k);
                for (int i = 0; i < 3; i++) {
                    int n = this.neighbour(t, i);
                    if (n < 0 || this.cavityStamp[n] != this.stamp) {
                        this.boundary.add(this.vertex(t, i));
                        this.boundary.add(this.vertex(t, i + 1));
                        this.boundary.add(n);
                    }
                }
            }
            for (int k = 0; k < this.cavity.size(); k++) {
                int t = this.cavity.getInt(k);
                this.vertices[3 * t] = -1;
                this.freeTriangles.add(t);
            }

            this.created.clear();
            for (int k = 0; k < this.boundary.size(); k += 3) {
                int a = this.boundary.getInt(k), b = this.boundary.getInt(k + 1), n = this.boundary.getInt(k + 2);
                // A point on the border of the texture splits the border edge it lies on.
                if (this.orient(a, b, p) == 0) {
                    continue;
                }
                int t = this.addTriangle(a, b, p);
                if (n >= 0) {
                    this.link(t, 0, n, this.edgeIndex(n, b, a));
                }
                this.fanStartingAt[a] = t;
                this.created.add(t);
            }
            // Each new triangle (a, b, p) meets the one starting at b along (b, p).
            for (int k = 0; k < this.created.size(); k++) {
                int t = this.created.getInt(k);
                int next = this.fanStartingAt[this.vertex(t, 1)];
                if (next >= 0) {
                    this.link(t, 1, next, 2);
                }
            }
            for (int k = 0; k < this.created.size(); k++) {
                this.fanStartingAt[this.vertex(this.created.getInt(k), 0)] = -1;
            }
            this.lastTriangle = this.created.getInt(this.created.size() - 1);
        }

        private boolean crosses(int p, int q, int a, int b) {
            return Long.signum(this.orient(p, q, a)) * Long.signum(this.orient(p, q, b)) < 0
                    && Long.signum(this.orient(a, b, p)) * Long.signum(this.orient(a, b, q)) < 0;
        }

        /**
         * The triangle with an edge from a to b, as (triangle << 2 | edge index), or -1 if there is none. Walks around
         * a in both directions, since a may lie on the texture's border.
         */
        private int findEdge(int a, int b) {
            int start = this.vertexTriangle[a];
            for (int direction = 0; direction < 2; direction++) {
                int t = start;
                do {
                    int i = this.edgeIndexOf(t, a);
                    if (this.vertex(t, i + 1) == b) {
                        return t << 2 | i;
                    }
                    // Counter-clockwise around a crosses the edge arriving at a, clockwise the edge leaving it.
                    t = direction == 0 ? this.neighbour(t, i + 2) : this.neighbour(t, i);
                } while (t >= 0 && t != start);
                if (t == start) {
                    break;
                }
            }
            return -1;
        }

        private int edgeIndexOf(int t, int a) {
            return this.vertex(t, 0) == a ? 0 : this.vertex(t, 1) == a ? 1 : 2;
        }

        /**
         * Makes the segment between texel corners (indexed x + y * stride) an edge, by flipping the edges that cross it.
         * No vertex lies in the middle of the segment.
         */
        void addConstraint(int pCorner, int qCorner) {
            int p = this.vertexId(pCorner), q = this.vertexId(qCorner);
            this.constraints.add(key(Math.min(p, q), Math.max(p, q)));
            if (this.findEdge(p, q) >= 0 || this.findEdge(q, p) >= 0) {
                return;
            }

            // Find the triangle at p that the segment leaves through, then walk along the segment to q.
            int t = -1, e = -1;
            int start = this.vertexTriangle[p];
            for (int direction = 0; direction < 2 && t < 0; direction++) {
                int u = start;
                do {
                    int i = this.edgeIndexOf(u, p);
                    int a = this.vertex(u, i + 1), b = this.vertex(u, i + 2);
                    if (this.orient(p, a, q) > 0 && this.orient(p, b, q) < 0) {
                        t = u;
                        e = (i + 1) % 3;
                        break;
                    }
                    u = direction == 0 ? this.neighbour(u, i + 2) : this.neighbour(u, i);
                } while (u >= 0 && u != start);
            }

            this.crossing.clear();
            while (true) {
                int a = this.vertex(t, e), b = this.vertex(t, e + 1);
                this.crossing.enqueue(key(a, b));
                int u = this.neighbour(t, e);
                int j = this.edgeIndex(u, b, a);
                if (this.vertex(u, j + 2) == q) {
                    break;
                }
                int exit = (j + 1) % 3;
                if (!this.crosses(p, q, this.vertex(u, exit), this.vertex(u, exit + 1))) {
                    exit = (j + 2) % 3;
                }
                t = u;
                e = exit;
            }

            while (!this.crossing.isEmpty()) {
                long edge = this.crossing.dequeueLong();
                int found = this.findEdge((int) (edge >>> 32), (int) edge);
                int f = found >> 2, i = found & 3;
                int a = this.vertex(f, i), b = this.vertex(f, i + 1), c = this.vertex(f, i + 2);
                int u = this.neighbour(f, i);
                int j = this.edgeIndex(u, b, a);
                int d = this.vertex(u, j + 2);
                // The quad a, d, b, c must be strictly convex for the flip to (c, d) to be valid.
                if (this.orient(a, d, c) > 0 && this.orient(d, b, c) > 0) {
                    this.flip(f, i, u, j);
                    if (this.crosses(p, q, c, d)) {
                        this.crossing.enqueue(key(c, d));
                    }
                } else {
                    this.crossing.enqueue(edge);
                }
            }
        }

        /**
         * Replaces edge i of t, shared with edge j of u, by the other diagonal of the quad they form.
         */
        private void flip(int t, int i, int u, int j) {
            int a = this.vertex(t, i), b = this.vertex(t, i + 1), c = this.vertex(t, i + 2);
            int d = this.vertex(u, j + 2);
            int bc = this.neighbour(t, i + 1), ca = this.neighbour(t, i + 2);
            int ad = this.neighbour(u, j + 1), db = this.neighbour(u, j + 2);
            this.setTriangle(t, c, a, d);
            this.setTriangle(u, d, b, c);
            this.link(t, 0, ca, ca >= 0 ? this.edgeIndex(ca, a, c) : 0);
            this.link(t, 1, ad, ad >= 0 ? this.edgeIndex(ad, d, a) : 0);
            this.link(t, 2, u, 2);
            this.link(u, 0, db, db >= 0 ? this.edgeIndex(db, b, d) : 0);
            this.link(u, 1, bc, bc >= 0 ? this.edgeIndex(bc, c, b) : 0);
        }

        /**
         * The triangles inside the covered texels, with neighbouring triangles paired into quads where the pair is
         * strictly convex (so either diagonal split covers the same area) and doesn't straddle a constraint. Ten ints
         * per piece: x0, y0, x1, y1, x2, y2, x3, y3, then a texel the piece covers.
         */
        IntArrayList pieces(long[] covered) {
            int width = this.stride - 1;
            int[] texel = new int[this.triangleCount];
            boolean[] inside = new boolean[this.triangleCount];
            int insideCount = 0;
            for (int t = 0; t < this.triangleCount; t++) {
                if (!this.isAlive(t)) {
                    continue;
                }
                int a = this.vertex(t, 0), b = this.vertex(t, 1), c = this.vertex(t, 2);
                // The triangle never crosses a side face, so the texel under its centroid is covered exactly when the
                // whole triangle is.
                int tx = Math.floorDiv(this.xs[a] + this.xs[b] + this.xs[c], 3);
                int ty = Math.floorDiv(this.ys[a] + this.ys[b] + this.ys[c], 3);
                texel[t] = tx + ty * width;
                inside[t] = get(covered, texel[t]);
                if (inside[t]) {
                    insideCount++;
                }
            }

            // Pairing candidates: the edges of each triangle across which it forms a strictly convex quad with its
            // neighbour, stored as edge indices, three slots per triangle.
            int[] optionEdges = new int[3 * this.triangleCount];
            int[] optionCount = new int[this.triangleCount];
            for (int t = 0; t < this.triangleCount; t++) {
                if (!this.isAlive(t) || !inside[t]) {
                    continue;
                }
                for (int i = 0; i < 3; i++) {
                    int a = this.vertex(t, i), b = this.vertex(t, i + 1);
                    int u = this.neighbour(t, i);
                    if (u < 0 || !inside[u] || this.constraints.contains(key(Math.min(a, b), Math.max(a, b)))) {
                        continue;
                    }
                    int c = this.vertex(t, i + 2), d = this.vertex(u, this.edgeIndex(u, b, a) + 2);
                    if (this.isStrictlyConvex(a, d, b, c)) {
                        optionEdges[3 * t + optionCount[t]++] = i;
                    }
                }
            }

            // Triangles with fewer options are paired first, so that fewer are left without a partner.
            int[] order = new int[this.triangleCount];
            int n = 0;
            for (int count = 0; count <= 3; count++) {
                for (int t = 0; t < this.triangleCount; t++) {
                    if (optionCount[t] == count) {
                        order[n++] = t;
                    }
                }
            }

            boolean[] used = new boolean[this.triangleCount];
            IntArrayList pieces = new IntArrayList(10 * insideCount);
            for (int k = 0; k < n; k++) {
                int t = order[k];
                if (!this.isAlive(t) || !inside[t] || used[t]) {
                    continue;
                }
                int bestEdge = -1;
                int bestRemaining = Integer.MAX_VALUE;
                for (int o = 0; o < optionCount[t]; o++) {
                    int edge = optionEdges[3 * t + o];
                    int u = this.neighbour(t, edge);
                    if (used[u]) {
                        continue;
                    }
                    int remaining = 0;
                    for (int r = 0; r < optionCount[u]; r++) {
                        if (!used[this.neighbour(u, optionEdges[3 * u + r])]) remaining++;
                    }
                    if (remaining < bestRemaining) {
                        bestEdge = edge;
                        bestRemaining = remaining;
                    }
                }

                used[t] = true;
                if (bestEdge >= 0) {
                    int u = this.neighbour(t, bestEdge);
                    used[u] = true;
                    int a = this.vertex(t, bestEdge), b = this.vertex(t, bestEdge + 1), c = this.vertex(t, bestEdge + 2);
                    int d = this.vertex(u, this.edgeIndex(u, b, a) + 2);
                    this.addCorners(pieces, a, d, b, c);
                } else {
                    this.addCorners(pieces, this.vertex(t, 0), this.vertex(t, 1), this.vertex(t, 2), this.vertex(t, 2));
                }
                pieces.add(texel[t] % width);
                pieces.add(texel[t] / width);
            }
            return pieces;
        }

        private void addCorners(IntArrayList pieces, int a, int b, int c, int d) {
            pieces.add(this.xs[a]);
            pieces.add(this.ys[a]);
            pieces.add(this.xs[b]);
            pieces.add(this.ys[b]);
            pieces.add(this.xs[c]);
            pieces.add(this.ys[c]);
            pieces.add(this.xs[d]);
            pieces.add(this.ys[d]);
        }

        private boolean isStrictlyConvex(int a, int b, int c, int d) {
            return this.orient(a, b, c) > 0 && this.orient(b, c, d) > 0 && this.orient(c, d, a) > 0 && this.orient(d, a, b) > 0;
        }
    }
}
