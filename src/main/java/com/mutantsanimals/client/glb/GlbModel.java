package com.mutantsanimals.client.glb;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

import java.io.IOException;
import java.io.InputStream;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * Minimal glTF 2.0 binary (.glb) loader with CPU skinning and keyframe animation
 * (rotation + translation channels, LINEAR interpolation). No Minecraft dependencies.
 */
public final class GlbModel {

    /** One animation clip. */
    public static final class Clip {
        public final String name;
        public final float duration;
        final int[] node;
        final boolean[] isRot;
        final float[][] times;
        final float[][] values;

        Clip(String name, float duration, int[] node, boolean[] isRot, float[][] times, float[][] values) {
            this.name = name;
            this.duration = duration;
            this.node = node;
            this.isRot = isRot;
            this.times = times;
            this.values = values;
        }
    }

    /** Scratch data for one posed skeleton. */
    public static final class Pose {
        final float[] rot;
        final float[] trans;
        final float[] globals;
        final float[] skin;
        final float[] local = new float[16];

        Pose(int nodes, int joints) {
            rot = new float[nodes * 4];
            trans = new float[nodes * 3];
            globals = new float[nodes * 16];
            skin = new float[joints * 16];
        }
    }

    public final int vertexCount;
    public final float[] positions;
    public final float[] normals;
    public final float[] uvs;
    public final int[] indices;

    private final int[] jointIdx;      // 4 per vertex
    private final float[] weights;     // 4 per vertex
    private final int nodeCount;
    private final int jointCount;
    private final int[] parent;
    private final int[] order;         // parents before children
    private final float[] defRot;
    private final float[] defTrans;
    private final int[] jointNodes;
    private final float[] inverseBind;
    private final Map<String, Clip> clips = new HashMap<>();

    public Clip getClip(String name) {
        return clips.get(name.toLowerCase(Locale.ROOT));
    }

    public Pose createPose() {
        return new Pose(nodeCount, jointCount);
    }

    // ------------------------------------------------------------------ loading

    public static GlbModel load(InputStream in) throws IOException {
        byte[] data = in.readAllBytes();
        ByteBuffer buf = ByteBuffer.wrap(data).order(ByteOrder.LITTLE_ENDIAN);
        if (data.length < 20 || buf.getInt(0) != 0x46546C67) {
            throw new IOException("Not a GLB file");
        }
        int pos = 12;
        JsonObject json = null;
        int binStart = -1;
        while (pos + 8 <= data.length) {
            int len = buf.getInt(pos);
            int type = buf.getInt(pos + 4);
            int start = pos + 8;
            if (type == 0x4E4F534A) {
                json = JsonParser.parseString(new String(data, start, len, StandardCharsets.UTF_8)).getAsJsonObject();
            } else if (type == 0x004E4942) {
                binStart = start;
            }
            pos = start + len;
        }
        if (json == null || binStart < 0) {
            throw new IOException("GLB is missing JSON or BIN chunk");
        }
        return new GlbModel(json, buf, binStart);
    }

    private GlbModel(JsonObject root, ByteBuffer buf, int bin) throws IOException {
        // ---- mesh (first primitive of first mesh)
        JsonObject prim = root.getAsJsonArray("meshes").get(0).getAsJsonObject()
                .getAsJsonArray("primitives").get(0).getAsJsonObject();
        JsonObject attr = prim.getAsJsonObject("attributes");
        positions = readFloats(root, buf, bin, attr.get("POSITION").getAsInt());
        normals = attr.has("NORMAL") ? readFloats(root, buf, bin, attr.get("NORMAL").getAsInt()) : new float[positions.length];
        uvs = readFloats(root, buf, bin, attr.get("TEXCOORD_0").getAsInt());
        vertexCount = positions.length / 3;

        float[] j = readFloats(root, buf, bin, attr.get("JOINTS_0").getAsInt());
        jointIdx = new int[j.length];
        for (int i = 0; i < j.length; i++) jointIdx[i] = (int) j[i];
        weights = readFloats(root, buf, bin, attr.get("WEIGHTS_0").getAsInt());

        float[] idxF = readFloats(root, buf, bin, prim.get("indices").getAsInt());
        indices = new int[idxF.length];
        for (int i = 0; i < idxF.length; i++) indices[i] = (int) idxF[i];

        // ---- nodes
        JsonArray nodes = root.getAsJsonArray("nodes");
        nodeCount = nodes.size();
        parent = new int[nodeCount];
        java.util.Arrays.fill(parent, -1);
        defRot = new float[nodeCount * 4];
        defTrans = new float[nodeCount * 3];
        for (int i = 0; i < nodeCount; i++) {
            JsonObject n = nodes.get(i).getAsJsonObject();
            defRot[i * 4 + 3] = 1f;
            if (n.has("rotation")) {
                JsonArray r = n.getAsJsonArray("rotation");
                for (int k = 0; k < 4; k++) defRot[i * 4 + k] = r.get(k).getAsFloat();
            }
            if (n.has("translation")) {
                JsonArray t = n.getAsJsonArray("translation");
                for (int k = 0; k < 3; k++) defTrans[i * 3 + k] = t.get(k).getAsFloat();
            }
            if (n.has("children")) {
                for (JsonElement c : n.getAsJsonArray("children")) parent[c.getAsInt()] = i;
            }
        }
        // topological order: repeatedly emit nodes whose parent is already emitted
        order = new int[nodeCount];
        boolean[] done = new boolean[nodeCount];
        int cnt = 0;
        while (cnt < nodeCount) {
            int before = cnt;
            for (int i = 0; i < nodeCount; i++) {
                if (!done[i] && (parent[i] < 0 || done[parent[i]])) {
                    done[i] = true;
                    order[cnt++] = i;
                }
            }
            if (cnt == before) throw new IOException("Cyclic node hierarchy");
        }

        // ---- skin
        JsonObject skin = root.getAsJsonArray("skins").get(0).getAsJsonObject();
        JsonArray js = skin.getAsJsonArray("joints");
        jointCount = js.size();
        jointNodes = new int[jointCount];
        for (int i = 0; i < jointCount; i++) jointNodes[i] = js.get(i).getAsInt();
        inverseBind = readFloats(root, buf, bin, skin.get("inverseBindMatrices").getAsInt());

        // ---- animations
        if (root.has("animations")) {
            for (JsonElement ae : root.getAsJsonArray("animations")) {
                JsonObject a = ae.getAsJsonObject();
                String name = a.has("name") ? a.get("name").getAsString() : "anim" + clips.size();
                JsonArray samplers = a.getAsJsonArray("samplers");
                List<int[]> meta = new ArrayList<>();
                List<float[]> ts = new ArrayList<>();
                List<float[]> vs = new ArrayList<>();
                float dur = 0f;
                for (JsonElement ce : a.getAsJsonArray("channels")) {
                    JsonObject c = ce.getAsJsonObject();
                    JsonObject target = c.getAsJsonObject("target");
                    String path = target.get("path").getAsString();
                    boolean rot = path.equals("rotation");
                    if (!rot && !path.equals("translation")) continue; // scale/weights unsupported
                    if (!target.has("node")) continue;
                    JsonObject s = samplers.get(c.get("sampler").getAsInt()).getAsJsonObject();
                    float[] t = readFloats(root, buf, bin, s.get("input").getAsInt());
                    float[] v = readFloats(root, buf, bin, s.get("output").getAsInt());
                    if (t.length == 0) continue;
                    meta.add(new int[]{target.get("node").getAsInt(), rot ? 1 : 0});
                    ts.add(t);
                    vs.add(v);
                    dur = Math.max(dur, t[t.length - 1]);
                }
                int n = meta.size();
                int[] node = new int[n];
                boolean[] isRot = new boolean[n];
                for (int i = 0; i < n; i++) {
                    node[i] = meta.get(i)[0];
                    isRot[i] = meta.get(i)[1] == 1;
                }
                clips.put(name.toLowerCase(Locale.ROOT),
                        new Clip(name, dur, node, isRot, ts.toArray(new float[0][]), vs.toArray(new float[0][])));
            }
        }
    }

    private static int compCount(String type) {
        switch (type) {
            case "SCALAR": return 1;
            case "VEC2": return 2;
            case "VEC3": return 3;
            case "VEC4": return 4;
            case "MAT2": return 4;
            case "MAT3": return 9;
            case "MAT4": return 16;
            default: throw new IllegalArgumentException("Unknown accessor type " + type);
        }
    }

    private static int compSize(int ct) {
        switch (ct) {
            case 5120: case 5121: return 1;
            case 5122: case 5123: return 2;
            case 5125: case 5126: return 4;
            default: throw new IllegalArgumentException("Unknown component type " + ct);
        }
    }

    private static float readComp(ByteBuffer b, int p, int ct) {
        switch (ct) {
            case 5126: return b.getFloat(p);
            case 5121: return b.get(p) & 0xFF;
            case 5120: return b.get(p);
            case 5123: return b.getShort(p) & 0xFFFF;
            case 5122: return b.getShort(p);
            case 5125: return (float) (b.getInt(p) & 0xFFFFFFFFL);
            default: throw new IllegalArgumentException("Unknown component type " + ct);
        }
    }

    private static float[] readFloats(JsonObject root, ByteBuffer buf, int bin, int accIdx) {
        JsonObject acc = root.getAsJsonArray("accessors").get(accIdx).getAsJsonObject();
        int count = acc.get("count").getAsInt();
        int comps = compCount(acc.get("type").getAsString());
        int ct = acc.get("componentType").getAsInt();
        JsonObject bv = root.getAsJsonArray("bufferViews").get(acc.get("bufferView").getAsInt()).getAsJsonObject();
        int base = bin
                + (bv.has("byteOffset") ? bv.get("byteOffset").getAsInt() : 0)
                + (acc.has("byteOffset") ? acc.get("byteOffset").getAsInt() : 0);
        int cs = compSize(ct);
        int stride = bv.has("byteStride") ? bv.get("byteStride").getAsInt() : cs * comps;
        float[] out = new float[count * comps];
        for (int i = 0; i < count; i++) {
            for (int c = 0; c < comps; c++) {
                out[i * comps + c] = readComp(buf, base + i * stride + c * cs, ct);
            }
        }
        return out;
    }

    // --------------------------------------------------------------- animation

    /** Samples a clip at the given time (seconds, looped) into the pose. A null clip gives the bind pose. */
    public void sample(Clip clip, float time, Pose pose) {
        System.arraycopy(defRot, 0, pose.rot, 0, defRot.length);
        System.arraycopy(defTrans, 0, pose.trans, 0, defTrans.length);
        if (clip == null || clip.duration <= 0f) return;

        float t = time % clip.duration;
        if (t < 0) t += clip.duration;

        for (int c = 0; c < clip.node.length; c++) {
            float[] ts = clip.times[c];
            float[] vs = clip.values[c];
            int n = ts.length;
            int lo = 0, hi = n;
            while (lo < hi) {
                int mid = (lo + hi) >>> 1;
                if (ts[mid] <= t) lo = mid + 1; else hi = mid;
            }
            int a = Math.max(lo - 1, 0);
            int b = Math.min(lo, n - 1);
            float f = (b == a) ? 0f : (t - ts[a]) / (ts[b] - ts[a]);
            int node = clip.node[c];
            if (clip.isRot[c]) {
                nlerp(vs, a * 4, vs, b * 4, f, pose.rot, node * 4);
            } else {
                for (int k = 0; k < 3; k++) {
                    float x = vs[a * 3 + k];
                    float y = vs[b * 3 + k];
                    pose.trans[node * 3 + k] = x + (y - x) * f;
                }
            }
        }
    }

    /** out = a * (1 - w) + b * w. out may be the same object as a. */
    public void blend(Pose a, Pose b, float w, Pose out) {
        if (w <= 0f) { if (out != a) copy(a, out); return; }
        if (w >= 1f) { if (out != b) copy(b, out); return; }
        for (int i = 0; i < nodeCount; i++) {
            nlerp(a.rot, i * 4, b.rot, i * 4, w, out.rot, i * 4);
            for (int k = 0; k < 3; k++) {
                float x = a.trans[i * 3 + k];
                float y = b.trans[i * 3 + k];
                out.trans[i * 3 + k] = x + (y - x) * w;
            }
        }
    }

    private static void copy(Pose from, Pose to) {
        System.arraycopy(from.rot, 0, to.rot, 0, from.rot.length);
        System.arraycopy(from.trans, 0, to.trans, 0, from.trans.length);
    }

    private static void nlerp(float[] a, int ao, float[] b, int bo, float f, float[] out, int oo) {
        float dot = a[ao] * b[bo] + a[ao + 1] * b[bo + 1] + a[ao + 2] * b[bo + 2] + a[ao + 3] * b[bo + 3];
        float sign = dot < 0f ? -1f : 1f;
        float x = a[ao] + (b[bo] * sign - a[ao]) * f;
        float y = a[ao + 1] + (b[bo + 1] * sign - a[ao + 1]) * f;
        float z = a[ao + 2] + (b[bo + 2] * sign - a[ao + 2]) * f;
        float w = a[ao + 3] + (b[bo + 3] * sign - a[ao + 3]) * f;
        float len = (float) Math.sqrt(x * x + y * y + z * z + w * w);
        if (len < 1e-8f) { x = 0; y = 0; z = 0; w = 1; len = 1; }
        out[oo] = x / len;
        out[oo + 1] = y / len;
        out[oo + 2] = z / len;
        out[oo + 3] = w / len;
    }

    // ---------------------------------------------------------------- skinning

    /** Computes joint skinning matrices (global * inverseBind) for the pose. */
    public void computeSkin(Pose p) {
        float[] l = p.local;
        for (int oi = 0; oi < nodeCount; oi++) {
            int i = order[oi];
            float x = p.rot[i * 4], y = p.rot[i * 4 + 1], z = p.rot[i * 4 + 2], w = p.rot[i * 4 + 3];
            float xx = x * x, yy = y * y, zz = z * z;
            float xy = x * y, xz = x * z, yz = y * z, wx = w * x, wy = w * y, wz = w * z;
            // column-major
            l[0] = 1 - 2 * (yy + zz); l[1] = 2 * (xy + wz);     l[2] = 2 * (xz - wy);      l[3] = 0;
            l[4] = 2 * (xy - wz);     l[5] = 1 - 2 * (xx + zz); l[6] = 2 * (yz + wx);      l[7] = 0;
            l[8] = 2 * (xz + wy);     l[9] = 2 * (yz - wx);     l[10] = 1 - 2 * (xx + yy); l[11] = 0;
            l[12] = p.trans[i * 3];   l[13] = p.trans[i * 3 + 1]; l[14] = p.trans[i * 3 + 2]; l[15] = 1;
            if (parent[i] < 0) {
                System.arraycopy(l, 0, p.globals, i * 16, 16);
            } else {
                mul(p.globals, parent[i] * 16, l, 0, p.globals, i * 16);
            }
        }
        for (int j = 0; j < jointCount; j++) {
            mul(p.globals, jointNodes[j] * 16, inverseBind, j * 16, p.skin, j * 16);
        }
    }

    /** o = a * b (column-major 4x4). o must not overlap a or b. */
    private static void mul(float[] a, int ao, float[] b, int bo, float[] o, int oo) {
        for (int c = 0; c < 4; c++) {
            for (int r = 0; r < 4; r++) {
                float s = 0f;
                for (int k = 0; k < 4; k++) s += a[ao + k * 4 + r] * b[bo + c * 4 + k];
                o[oo + c * 4 + r] = s;
            }
        }
    }

    /** Applies the pose's skin matrices to all vertices. Output arrays must have vertexCount*3 floats. */
    public void skinVertices(Pose p, float[] outPos, float[] outNrm) {
        float[] m = p.skin;
        for (int v = 0; v < vertexCount; v++) {
            float px = positions[v * 3], py = positions[v * 3 + 1], pz = positions[v * 3 + 2];
            float nx = normals[v * 3], ny = normals[v * 3 + 1], nz = normals[v * 3 + 2];
            float ox = 0, oy = 0, oz = 0, onx = 0, ony = 0, onz = 0;
            for (int k = 0; k < 4; k++) {
                float w = weights[v * 4 + k];
                if (w == 0f) continue;
                int o = jointIdx[v * 4 + k] * 16;
                ox += w * (m[o] * px + m[o + 4] * py + m[o + 8] * pz + m[o + 12]);
                oy += w * (m[o + 1] * px + m[o + 5] * py + m[o + 9] * pz + m[o + 13]);
                oz += w * (m[o + 2] * px + m[o + 6] * py + m[o + 10] * pz + m[o + 14]);
                onx += w * (m[o] * nx + m[o + 4] * ny + m[o + 8] * nz);
                ony += w * (m[o + 1] * nx + m[o + 5] * ny + m[o + 9] * nz);
                onz += w * (m[o + 2] * nx + m[o + 6] * ny + m[o + 10] * nz);
            }
            float len = (float) Math.sqrt(onx * onx + ony * ony + onz * onz);
            if (len > 1e-8f) { onx /= len; ony /= len; onz /= len; } else { ony = 1f; }
            outPos[v * 3] = ox; outPos[v * 3 + 1] = oy; outPos[v * 3 + 2] = oz;
            outNrm[v * 3] = onx; outNrm[v * 3 + 1] = ony; outNrm[v * 3 + 2] = onz;
        }
    }
}
