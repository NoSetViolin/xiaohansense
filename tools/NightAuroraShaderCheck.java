import meteordevelopment.meteorclient.renderer.NightWispMotion;
import meteordevelopment.meteorclient.renderer.NightTrailPath;
import org.lwjgl.glfw.GLFWErrorCallback;
import org.lwjgl.opengl.GL;
import java.nio.file.*;
import java.util.*;
import static org.lwjgl.glfw.GLFW.*;
import static org.lwjgl.opengl.GL33C.*;

/** Actual GPU execution for the ported hand shaders, plus the independent wisp simulation. */
public class NightAuroraShaderCheck {
    private static final Path DIR = Path.of("src/main/resources/assets/meteor-client/shaders");
    private static int checks, fbo, ubo, vao, vbo;
    private static int source, destination;
    private static final float[] uniform = new float[24];
    private static void check(String name, boolean result) {
        if (!result) throw new AssertionError(name);
        checks++;
    }
    public static void main(String[] args) throws Exception {
        GLFWErrorCallback error = GLFWErrorCallback.createPrint(System.err); error.set();
        if (!glfwInit()) throw new AssertionError("glfwInit");
        glfwWindowHint(GLFW_VISIBLE, GLFW_FALSE);
        glfwWindowHint(GLFW_CONTEXT_VERSION_MAJOR, 3); glfwWindowHint(GLFW_CONTEXT_VERSION_MINOR, 3);
        glfwWindowHint(GLFW_OPENGL_PROFILE, GLFW_OPENGL_CORE_PROFILE);
        long window = glfwCreateWindow(64,64,"Aurora checks",0,0);
        glfwMakeContextCurrent(window); GL.createCapabilities();
        List<Integer> programs = new ArrayList<>();
        try {
            for (String[] shaders : new String[][]{
                {"passthrough","night_sky"},{"night_curtain","night_curtain"},
                {"night_item_mask","night_item_mask"},{"night_wisp","night_wisp"}
            }) {
                int p = program(shaders[0], shaders[1]); programs.add(p);
                if (shaders[1].contains("sky") || shaders[1].contains("curtain")) {
                    int block = glGetUniformBlockIndex(p,"AuroraData");
                    check("Sky std140 layout", glGetActiveUniformBlocki(p,block,GL_UNIFORM_BLOCK_DATA_SIZE)==192);
                }
            }
            int glow=program("passthrough","night_hand_outline");
            programs.add(glow);
            for (int p : List.of(glow)) {
                int block=glGetUniformBlockIndex(p,"HandData");
                check("Hand std140 layout",glGetActiveUniformBlocki(p,block,GL_UNIFORM_BLOCK_DATA_SIZE)==96);
                glUniformBlockBinding(p,block,0);
                glUseProgram(p); glUniform1i(glGetUniformLocation(p,"Sampler0"),0);
            }
            vao=glGenVertexArrays(); glBindVertexArray(vao);
            vbo=glGenBuffers(); glBindBuffer(GL_ARRAY_BUFFER,vbo);
            glBufferData(GL_ARRAY_BUFFER,new float[]{-1,-1,1,-1,1,1,-1,1},GL_STATIC_DRAW);
            glEnableVertexAttribArray(0); glVertexAttribPointer(0,2,GL_FLOAT,false,8,0);
            ubo=glGenBuffers(); glBindBufferBase(GL_UNIFORM_BUFFER,0,ubo);
            fbo=glGenFramebuffers(); glBindFramebuffer(GL_FRAMEBUFFER,fbo);
            source=texture(); destination=texture();
            uniform[0]=uniform[1]=64; uniform[2]=uniform[3]=128;
            uniform[4]=0; uniform[5]=0; uniform[6]=1; uniform[7]=1;
            uniform[8]=1; uniform[9]=.5f; uniform[10]=.78f; uniform[11]=.65f;
            uniform[12]=.89f; uniform[13]=.76f; uniform[14]=1; uniform[15]=.22f;
            uniform[16]=1; uniform[17]=1; uniform[18]=1; uniform[19]=1.5f;
            uniform[20]=0;uniform[21]=0;uniform[22]=1;uniform[23]=1;
            float[] empty=new float[64*64*4]; upload(empty);
            draw(glow); check("Empty item mask does not tint the world",maxAlpha(read())==0);
            float[] mask=empty.clone();
            for(int y=20;y<44;y++)for(int x=28;x<36;x++)for(int c=0;c<4;c++)mask[(y*64+x)*4+c]=1;
            upload(mask);draw(glow);float[] a=read();
            check("Thin contour visible",a[(30*64+28)*4+3]>.1);
            check("No expanded halo",a[(30*64+27)*4+3]==0 && a[(30*64+36)*4+3]==0);
            int interior=0,filled=0;
            for(int y=21;y<43;y++)for(int x=29;x<35;x++){interior++;if(a[(y*64+x)*4+3]>.02)filled++;}
            check("Cracks preserve unfilled material between lines",filled<interior*3/4);
            check("Default density produces interior cracks",filled>0);
            uniform[19]=0;draw(glow);float[] contourOnly=read();
            boolean clearInterior=true;
            for(int y=21;y<43;y++)for(int x=29;x<35;x++)clearInterior &= contourOnly[(y*64+x)*4+3]==0;
            check("Zero crack density leaves the interior clear",clearInterior);
            check("Zero crack density keeps the contour",contourOnly[(30*64+28)*4+3]>.1);
            uniform[19]=1.5f;
            for(float r:a)if(!Float.isFinite(r))throw new AssertionError("Nonfinite contour");
            check("Contour shader finite",true);
            check("Distant pixels unchanged",a[3]==0);
            draw(glow); check("Static time is deterministic",Arrays.equals(a,read()));
            uniform[16]=10; draw(glow); check("Edge flow and cracks animate",!Arrays.equals(a,read()));
            uniform[11]=0; draw(glow); check("Zero strength removes glow",maxAlpha(read())==0);
            // A fully covered item should contain fracture lines in every region, not
            // just randomly enabled patches. Empty material between lines stays intact.
            Arrays.fill(mask,1);
            upload(mask);uniform[11]=.65f;uniform[16]=2;uniform[19]=1.5f;
            draw(glow);float[] network=read();
            for(int qy=0;qy<2;qy++)for(int qx=0;qx<2;qx++){
                int lit=0,clear=0;
                for(int y=qy*32;y<(qy+1)*32;y++)for(int x=qx*32;x<(qx+1)*32;x++){
                    float alpha=network[(y*64+x)*4+3];
                    if(alpha>.025)lit++;if(alpha<.001)clear++;
                }
                check("Crack network reaches quadrant "+qx+","+qy,lit>40);
                check("Material remains visible in quadrant "+qx+","+qy,clear>100);
            }
            check("No GL errors",glGetError()==GL_NO_ERROR);
            wisps();
            ribbonChecks(programs.get(3));
            System.out.println("PASS: "+checks+" Aurora GPU/motion assertions.");
        } finally {
            for(int p:programs)glDeleteProgram(p);
            glDeleteTextures(source);glDeleteTextures(destination);
            glDeleteFramebuffers(fbo);glDeleteBuffers(ubo);glDeleteBuffers(vbo);glDeleteVertexArrays(vao);
            glfwDestroyWindow(window);glfwTerminate();error.free();
        }
    }
    private static void wisps() {
        var m=new NightWispMotion();
        for(int i=0;i<600;i++) {
            long t=1_000_000_000L+i*8_333_333L;
            var points=new NightWispMotion.Point[3];
            for(int j=0;j<3;j++)points[j]=NightWispMotion.weapon(j,i/120.0,1,1,7);
            m.update(t,0,points,.35);
        }
        for(var trail:m.trails)check("Trail bounded",trail.size()<=44 && trail.size()>20);
        check("Lights follow independent curves",m.points[0].minus(m.points[1]).length()>.001);
        for (int hand : new int[]{7, 58}) {
            double closest = Double.POSITIVE_INFINITY;
            for (int frame = 0; frame < 7200; frame++) {
                for (int orb = 0; orb < 3; orb++) {
                    var a = NightWispMotion.weapon(orb, frame / 60.0, 1, 1, hand);
                    var b = NightWispMotion.weapon((orb + 1) % 3, frame / 60.0, 1, 1, hand);
                    closest = Math.min(closest, a.minus(b).length());
                }
            }
            check("Separate orbits on hand " + hand, closest > .12);
        }
        m.clear(); check("History clears on item change",m.points[0]==null && m.trails[0].isEmpty());
        NightWispMotion.Point reference = null;
        for (int fps : new int[]{15, 30, 60, 144}) {
            m.clear();
            for (int frame = 0; frame <= fps; frame++) {
                double time = (double) frame / fps;
                var target = new NightWispMotion.Point(time, -time, 0);
                m.update(1_000_000_000L + Math.round(time * 1e9), 0, new NightWispMotion.Point[]{target, target, target}, .35);
            }
            if (reference == null) reference = m.points[0];
            check("Frame independent follow at " + fps, m.points[0].minus(reference).length() < 1e-7);
            check("Fixed-time samples at " + fps, m.trails[0].size() == 42);
        }
        m.update(3_000_000_000L, 0, m.points.clone(), .35);
        check("A long stall breaks the trail", m.trails[0].size() == 1);
    }
    private static void ribbonChecks(int program) {
        var samples = new ArrayDeque<NightWispMotion.Sample>();
        double[][] turns = {{-.6, -.3}, {0, -.3}, {0, .35}, {0, .35}, {0, -.2}, {.35, -.2}};
        long now = 0;
        for (var p : turns) {
            now += 8_333_333L;
            samples.addLast(new NightWispMotion.Sample(new NightWispMotion.Point(p[0], p[1], 0), now));
        }
        var head = samples.getLast().point;
        var vertices = java.nio.FloatBuffer.allocate(384 * 6 * 8);
        int[] signs = {-1,-1, 1,-1, 1,1, 1,1, -1,1, -1,-1};
        NightTrailPath.draw(samples, head, now, .35, 1, .12, (x, y, radius, weight) -> {
            if (!Double.isFinite(x + y + radius + weight) || radius <= 0 || radius > .12 || weight > .33)
                throw new AssertionError("Invalid brush at reversal");
            for (int i = 0; i < signs.length; i += 2) {
                vertices.put((float) (x + signs[i] * radius)).put((float) (y + signs[i+1] * radius));
                vertices.put(signs[i]).put(signs[i+1]).put(1).put(1).put(1).put((float) weight);
            }
        });
        check("Round trail stays within the sample and arc budgets", vertices.position() > 0 && vertices.hasRemaining());
        glUseProgram(program);
        glBindBuffer(GL_ARRAY_BUFFER, vbo);
        glBufferData(GL_ARRAY_BUFFER, Arrays.copyOf(vertices.array(), vertices.position()), GL_STREAM_DRAW);
        glVertexAttribPointer(0, 2, GL_FLOAT, false, 32, 0);
        glEnableVertexAttribArray(1);
        glVertexAttribPointer(1, 2, GL_FLOAT, false, 32, 8);
        glEnableVertexAttribArray(2);
        glVertexAttribPointer(2, 4, GL_FLOAT, false, 32, 16);
        glClearColor(0, 0, 0, 0);
        glClear(GL_COLOR_BUFFER_BIT);
        glEnable(GL_BLEND);
        glBlendFunc(GL_ONE, GL_ONE);
        glDrawArrays(GL_TRIANGLES, 0, vertices.position() / 8);
        glDisable(GL_BLEND);
        float[] rendered = read();
        for (int y = 23; y <= 42; y++) {
            if (rendered[(y * 64 + 32) * 4 + 3] < .02) throw new AssertionError("Gap at reversal " + y);
        }
        check("GPU brush stays continuous through the reversal", true);
        check("GPU brush has no spike beyond the turn", rendered[(47 * 64 + 32) * 4 + 3] == 0);
        check("GPU brush reaches the moving head", rendered[(25 * 64 + 42) * 4 + 3] > .05);
        check("Trail GPU path has no errors", glGetError() == GL_NO_ERROR);
    }
    private static float maxAlpha(float[] a){float m=0;for(int i=3;i<a.length;i+=4)m=Math.max(m,a[i]);return m;}
    private static int texture(){
        int t=glGenTextures();glBindTexture(GL_TEXTURE_2D,t);
        glTexImage2D(GL_TEXTURE_2D,0,GL_RGBA32F,64,64,0,GL_RGBA,GL_FLOAT,(float[])null);
        glTexParameteri(GL_TEXTURE_2D,GL_TEXTURE_MIN_FILTER,GL_LINEAR);glTexParameteri(GL_TEXTURE_2D,GL_TEXTURE_MAG_FILTER,GL_LINEAR);
        glTexParameteri(GL_TEXTURE_2D,GL_TEXTURE_WRAP_S,GL_CLAMP_TO_EDGE);glTexParameteri(GL_TEXTURE_2D,GL_TEXTURE_WRAP_T,GL_CLAMP_TO_EDGE);
        return t;
    }
    private static void upload(float[] pixels){glBindTexture(GL_TEXTURE_2D,source);glTexSubImage2D(GL_TEXTURE_2D,0,0,0,64,64,GL_RGBA,GL_FLOAT,pixels);}
    private static void draw(int program){
        glUseProgram(program);glBindBuffer(GL_UNIFORM_BUFFER,ubo);glBufferData(GL_UNIFORM_BUFFER,uniform,GL_STREAM_DRAW);
        glBindFramebuffer(GL_FRAMEBUFFER,fbo);glFramebufferTexture2D(GL_FRAMEBUFFER,GL_COLOR_ATTACHMENT0,GL_TEXTURE_2D,destination,0);
        glViewport(0,0,64,64);glActiveTexture(GL_TEXTURE0);glBindTexture(GL_TEXTURE_2D,source);
        glDrawArrays(GL_TRIANGLE_FAN,0,4);
    }
    private static float[] read(){float[] a=new float[64*64*4];glReadPixels(0,0,64,64,GL_RGBA,GL_FLOAT,a);return a;}
    private static int program(String vs,String fs)throws Exception{
        int p=glCreateProgram(),v=shader(GL_VERTEX_SHADER,Files.readString(DIR.resolve(vs+".vsh"))),
            f=shader(GL_FRAGMENT_SHADER,Files.readString(DIR.resolve(fs+".fsh")));
        glAttachShader(p,v);glAttachShader(p,f);glLinkProgram(p);
        if(glGetProgrami(p,GL_LINK_STATUS)==0)throw new AssertionError(fs+": "+glGetProgramInfoLog(p));
        glDeleteShader(v);glDeleteShader(f);checks++;return p;
    }
    private static int shader(int type,String text){
        int s=glCreateShader(type);glShaderSource(s,text);glCompileShader(s);
        if(glGetShaderi(s,GL_COMPILE_STATUS)==0)throw new AssertionError(glGetShaderInfoLog(s));return s;
    }
}
