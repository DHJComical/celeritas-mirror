package net.irisshaders.iris.compat.sodium.impl.vertex_format.terrain_xhfp;

import org.embeddedt.embeddium.impl.gl.attribute.GlVertexAttributeFormat;
import org.embeddedt.embeddium.impl.gl.attribute.GlVertexFormat;
import org.embeddedt.embeddium.impl.render.chunk.vertex.format.ChunkMeshFormats;
import org.embeddedt.embeddium.impl.render.chunk.vertex.format.ChunkVertexEncoder;
import org.embeddedt.embeddium.impl.render.chunk.vertex.format.ChunkVertexLayout;
import org.embeddedt.embeddium.impl.render.chunk.vertex.format.ChunkVertexType;
import org.embeddedt.embeddium.impl.render.chunk.vertex.format.impl.QuadRelativeChunkVertex;

import java.util.Map;

/**
 * Like HFPModelVertexType, but extended to support Iris.
 * <p>
 * The layout is {@link QuadRelativeChunkVertex}'s, with these fields in its extension bits:
 * <ul>
 *     <li>Bits 0-5: the block's position relative to the block containing the quad's origin, 2 bits per axis. The
 *     value is the origin's block minus the block's own, plus 1.</li>
 *     <li>Bit 6: whether {@code at_midBlock} has an offset.</li>
 *     <li>Bits 7-10: the block's light emission.</li>
 *     <li>Bit 11: the render type of {@code mc_Entity}.</li>
 *     <li>Bits 12-27: the block ID of {@code mc_Entity}, signed.</li>
 * </ul>
 * The header is extended with inputs that are constant across a quad:
 * <ul>
 *     <li>Word 2: the tangent as signed normalized bytes.</li>
 *     <li>Word 3: the normal as signed normalized bytes, then the low 4 bits of the mid texture coordinate's
 *     U and V.</li>
 *     <li>Word 4: the high 16 bits of the mid texture coordinate's U and V.</li>
 * </ul>
 * The mid texture coordinate is on the same 2<sup>-20</sup> grid as the vertices' texture coordinates.
 */
public class XHFPModelVertexType implements ChunkVertexType {
	public static final QuadRelativeChunkVertex BASE_VERTEX_TYPE = ChunkMeshFormats.QUAD_RELATIVE;

	public static final int HEADER_STRIDE = 20;

	static final String TANGENT = "celeritas_Tangent";
	static final String NORMAL = "celeritas_Normal";
	static final String MID_TEX_COORD_LOW = "celeritas_MidTexCoordLow";
	static final String MID_TEX_COORD_HIGH = "celeritas_MidTexCoordHigh";

	public static final GlVertexFormat HEADER_FORMAT = GlVertexFormat.builder(HEADER_STRIDE)
			.addAllElements(QuadRelativeChunkVertex.HEADER_FORMAT)
			.addElement(TANGENT, 8, GlVertexAttributeFormat.BYTE, 4, true, false)
			.addElement(NORMAL, 12, GlVertexAttributeFormat.BYTE, 3, true, false)
			.addElement(MID_TEX_COORD_LOW, 15, GlVertexAttributeFormat.UNSIGNED_BYTE, 1, false, true)
			.addElement(MID_TEX_COORD_HIGH, 16, GlVertexAttributeFormat.UNSIGNED_SHORT, 2, false, true)
			.build();

	public static final ChunkVertexLayout LAYOUT = ChunkVertexLayout.withHeader(QuadRelativeChunkVertex.VERTEX_FORMAT, HEADER_FORMAT, 4);

	/**
	 * GLSL reading the extension bits, shifted down to bit 0.
	 */
	public static final String EXTENSION = "(" + QuadRelativeChunkVertex.QUAD_DATA + ".y >> " + QuadRelativeChunkVertex.EXTENSION_SHIFT + "u)";

	/**
	 * GLSL decoding the quad inputs stored in the header, by input name. Directions are renormalized, since signed
	 * normalized bytes don't decode to unit length.
	 */
	public static final Map<String, String> STORED_QUAD_INPUTS = Map.of(
			"iris_Normal", "iris_NormalizeOrZero(" + NORMAL + ")",
			"at_tangent", "vec4(iris_NormalizeOrZero(" + TANGENT + ".xyz), " + TANGENT + ".w)",
			"mc_midTexCoord", "(vec2((uvec2(" + MID_TEX_COORD_HIGH + ") << 4u) | ((uvec2(" + MID_TEX_COORD_LOW
					+ ") >> uvec2(0u, 4u)) & uvec2(0xFu))) * (1.0 / 1048576.0))");

	@Override
	public ChunkVertexLayout getLayout() {
		return LAYOUT;
	}

	@Override
	public String getShaderLibrary() {
		return BASE_VERTEX_TYPE.getShaderLibrary();
	}

	@Override
	public ChunkVertexEncoder createEncoder() {
		return new XHFPTerrainVertex();
	}
}
