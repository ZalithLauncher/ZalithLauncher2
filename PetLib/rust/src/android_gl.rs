//! PetModel legacy 预览的 Android OpenGL ES 3 渲染路径。

use std::ffi::{c_char, c_void, CString};
use std::sync::Arc;

use glam::{Mat4, Vec2};

use crate::lighting::{Lighting, LIGHT_LEVELS};
use crate::model::ModelData;
use crate::pose::Skeleton;
use crate::render;
use crate::skin::Texture;

type GLenum = u32;
type GLboolean = u8;
type GLbitfield = u32;
type GLint = i32;
type GLuint = u32;
type GLsizei = i32;
type GLsizeiptr = isize;

const GL_FALSE: GLboolean = 0;
const GL_TRUE: GLboolean = 1;
const GL_NO_ERROR: GLenum = 0;
const GL_FLOAT: GLenum = 0x1406;
const GL_UNSIGNED_BYTE: GLenum = 0x1401;
const GL_UNSIGNED_INT: GLenum = 0x1405;
const GL_TRIANGLES: GLenum = 0x0004;
const GL_ARRAY_BUFFER: GLenum = 0x8892;
const GL_ELEMENT_ARRAY_BUFFER: GLenum = 0x8893;
const GL_STATIC_DRAW: GLenum = 0x88E4;
const GL_VERTEX_SHADER: GLenum = 0x8B31;
const GL_FRAGMENT_SHADER: GLenum = 0x8B30;
const GL_COMPILE_STATUS: GLenum = 0x8B81;
const GL_LINK_STATUS: GLenum = 0x8B82;
const GL_INFO_LOG_LENGTH: GLenum = 0x8B84;
const GL_TEXTURE_2D: GLenum = 0x0DE1;
const GL_TEXTURE0: GLenum = 0x84C0;
const GL_TEXTURE1: GLenum = 0x84C1;
const GL_TEXTURE_MIN_FILTER: GLenum = 0x2801;
const GL_TEXTURE_MAG_FILTER: GLenum = 0x2800;
const GL_TEXTURE_WRAP_S: GLenum = 0x2802;
const GL_TEXTURE_WRAP_T: GLenum = 0x2803;
const GL_NEAREST: GLint = 0x2600;
const GL_CLAMP_TO_EDGE: GLint = 0x812F;
const GL_UNPACK_ALIGNMENT: GLenum = 0x0CF5;
const GL_RGBA: GLenum = 0x1908;
const GL_RED: GLenum = 0x1903;
const GL_RGBA8: GLint = 0x8058;
const GL_R8: GLint = 0x8229;
const GL_FRAMEBUFFER: GLenum = 0x8D40;
const GL_COLOR_ATTACHMENT0: GLenum = 0x8CE0;
const GL_DEPTH_ATTACHMENT: GLenum = 0x8D00;
const GL_RENDERBUFFER: GLenum = 0x8D41;
const GL_DEPTH_COMPONENT24: GLenum = 0x81A6;
const GL_FRAMEBUFFER_COMPLETE: GLenum = 0x8CD5;
const GL_COLOR_BUFFER_BIT: GLbitfield = 0x0000_4000;
const GL_DEPTH_BUFFER_BIT: GLbitfield = 0x0000_0100;
const GL_DEPTH_TEST: GLenum = 0x0B71;
const GL_LESS: GLenum = 0x0201;
const GL_CULL_FACE: GLenum = 0x0B44;
const GL_BACK: GLenum = 0x0405;
const GL_CCW: GLenum = 0x0901;
const GL_BLEND: GLenum = 0x0BE2;
const GL_ONE: GLenum = 1;
const GL_ONE_MINUS_SRC_ALPHA: GLenum = 0x0303;
const GL_FUNC_ADD: GLenum = 0x8006;
const GL_DITHER: GLenum = 0x0BD0;
const GL_SCISSOR_TEST: GLenum = 0x0C11;
const GL_STENCIL_TEST: GLenum = 0x0B90;
const GL_POLYGON_OFFSET_FILL: GLenum = 0x8037;

#[link(name = "GLESv3")]
unsafe extern "C" {
    fn glGetError() -> GLenum;
    fn glCreateShader(kind: GLenum) -> GLuint;
    fn glShaderSource(
        shader: GLuint,
        count: GLsizei,
        sources: *const *const c_char,
        lengths: *const GLint,
    );
    fn glCompileShader(shader: GLuint);
    fn glGetShaderiv(shader: GLuint, name: GLenum, value: *mut GLint);
    fn glGetShaderInfoLog(
        shader: GLuint,
        capacity: GLsizei,
        length: *mut GLsizei,
        log: *mut c_char,
    );
    fn glDeleteShader(shader: GLuint);
    fn glCreateProgram() -> GLuint;
    fn glAttachShader(program: GLuint, shader: GLuint);
    fn glLinkProgram(program: GLuint);
    fn glGetProgramiv(program: GLuint, name: GLenum, value: *mut GLint);
    fn glGetProgramInfoLog(
        program: GLuint,
        capacity: GLsizei,
        length: *mut GLsizei,
        log: *mut c_char,
    );
    fn glDeleteProgram(program: GLuint);
    fn glUseProgram(program: GLuint);
    fn glGetUniformLocation(program: GLuint, name: *const c_char) -> GLint;
    fn glUniform1i(location: GLint, value: GLint);
    fn glUniform1f(location: GLint, value: f32);
    fn glUniform3f(location: GLint, x: f32, y: f32, z: f32);
    fn glUniformMatrix4fv(
        location: GLint,
        count: GLsizei,
        transpose: GLboolean,
        value: *const f32,
    );
    fn glGenBuffers(count: GLsizei, buffers: *mut GLuint);
    fn glBindBuffer(target: GLenum, buffer: GLuint);
    fn glBufferData(target: GLenum, size: GLsizeiptr, data: *const c_void, usage: GLenum);
    fn glDeleteBuffers(count: GLsizei, buffers: *const GLuint);
    fn glGenVertexArrays(count: GLsizei, arrays: *mut GLuint);
    fn glBindVertexArray(array: GLuint);
    fn glDeleteVertexArrays(count: GLsizei, arrays: *const GLuint);
    fn glEnableVertexAttribArray(index: GLuint);
    fn glVertexAttribPointer(
        index: GLuint,
        size: GLint,
        kind: GLenum,
        normalized: GLboolean,
        stride: GLsizei,
        pointer: *const c_void,
    );
    fn glDrawElements(
        mode: GLenum,
        count: GLsizei,
        kind: GLenum,
        indices: *const c_void,
    );
    fn glDrawArrays(mode: GLenum, first: GLint, count: GLsizei);
    fn glGenTextures(count: GLsizei, textures: *mut GLuint);
    fn glActiveTexture(texture: GLenum);
    fn glBindTexture(target: GLenum, texture: GLuint);
    fn glTexParameteri(target: GLenum, name: GLenum, value: GLint);
    fn glTexImage2D(
        target: GLenum,
        level: GLint,
        internal_format: GLint,
        width: GLsizei,
        height: GLsizei,
        border: GLint,
        format: GLenum,
        kind: GLenum,
        pixels: *const c_void,
    );
    fn glPixelStorei(name: GLenum, value: GLint);
    fn glDeleteTextures(count: GLsizei, textures: *const GLuint);
    fn glGenFramebuffers(count: GLsizei, framebuffers: *mut GLuint);
    fn glBindFramebuffer(target: GLenum, framebuffer: GLuint);
    fn glFramebufferTexture2D(
        target: GLenum,
        attachment: GLenum,
        texture_target: GLenum,
        texture: GLuint,
        level: GLint,
    );
    fn glCheckFramebufferStatus(target: GLenum) -> GLenum;
    fn glDeleteFramebuffers(count: GLsizei, framebuffers: *const GLuint);
    fn glGenRenderbuffers(count: GLsizei, renderbuffers: *mut GLuint);
    fn glBindRenderbuffer(target: GLenum, renderbuffer: GLuint);
    fn glRenderbufferStorage(target: GLenum, format: GLenum, width: GLsizei, height: GLsizei);
    fn glFramebufferRenderbuffer(
        target: GLenum,
        attachment: GLenum,
        renderbuffer_target: GLenum,
        renderbuffer: GLuint,
    );
    fn glDeleteRenderbuffers(count: GLsizei, renderbuffers: *const GLuint);
    fn glViewport(x: GLint, y: GLint, width: GLsizei, height: GLsizei);
    fn glClearColor(red: f32, green: f32, blue: f32, alpha: f32);
    fn glClearDepthf(depth: f32);
    fn glClear(mask: GLbitfield);
    fn glEnable(capability: GLenum);
    fn glDisable(capability: GLenum);
    fn glDepthFunc(function: GLenum);
    fn glDepthMask(enabled: GLboolean);
    fn glColorMask(red: GLboolean, green: GLboolean, blue: GLboolean, alpha: GLboolean);
    fn glCullFace(mode: GLenum);
    fn glFrontFace(mode: GLenum);
    fn glBlendFunc(source: GLenum, destination: GLenum);
    fn glBlendEquation(mode: GLenum);
}

const MODEL_VERTEX_SHADER: &str = r#"#version 300 es
precision highp float;
layout(location = 0) in vec3 a_position;
layout(location = 1) in vec2 a_uv;
layout(location = 2) in vec3 a_normal;
uniform mat4 u_world;
uniform mat4 u_view_projection;
uniform vec3 u_light_direction;
uniform float u_contrast;
uniform float u_brightness;
out vec2 v_uv;
out float v_shade;
void main() {
    vec4 world = u_world * vec4(a_position, 1.0);
    gl_Position = u_view_projection * world;
    v_uv = a_uv;
    vec3 normal = normalize(mat3(u_world) * a_normal);
    float t = (dot(normal, u_light_direction) + 1.0) * 0.5;
    t = clamp(0.5 + (t - 0.5) * u_contrast, 0.0, 1.0);
    v_shade = (0.35 + 0.65 * t) * u_brightness;
}
"#;

const MODEL_FRAGMENT_SHADER: &str = r#"#version 300 es
precision highp float;
precision highp int;
uniform sampler2D u_texture;
uniform sampler2D u_lut;
in vec2 v_uv;
in float v_shade;
out vec4 out_color;
void main() {
    vec4 base = texture(u_texture, v_uv);
    int alpha = int(floor(base.a * 255.0 + 0.5));
    if (alpha < 16) {
        discard;
    }
    int level = int(floor(clamp(v_shade / 1.5, 0.0, 1.0) * 127.0 + 0.5));
    int red = int(floor(base.r * 255.0 + 0.5));
    int green = int(floor(base.g * 255.0 + 0.5));
    int blue = int(floor(base.b * 255.0 + 0.5));
    vec3 lit = vec3(
        texelFetch(u_lut, ivec2(red, level * 3), 0).r,
        texelFetch(u_lut, ivec2(green, level * 3 + 1), 0).r,
        texelFetch(u_lut, ivec2(blue, level * 3 + 2), 0).r
    );
    out_color = vec4(lit * base.a, base.a);
}
"#;

const NAME_TAG_VERTEX_SHADER: &str = r#"#version 300 es
precision highp float;
uniform mat4 u_view_projection;
uniform vec3 u_center;
uniform vec3 u_right;
uniform vec3 u_up;
uniform float u_half_width;
uniform float u_half_height;
out vec2 v_uv;
const vec2 CORNERS[6] = vec2[6](
    vec2(-1.0, 1.0), vec2(-1.0, -1.0), vec2(1.0, 1.0),
    vec2(1.0, 1.0), vec2(-1.0, -1.0), vec2(1.0, -1.0)
);
void main() {
    vec2 corner = CORNERS[gl_VertexID];
    vec3 world = u_center + u_right * (corner.x * u_half_width)
        + u_up * (corner.y * u_half_height);
    gl_Position = u_view_projection * vec4(world, 1.0);
    v_uv = vec2((corner.x + 1.0) * 0.5, (1.0 - corner.y) * 0.5);
}
"#;

const NAME_TAG_FRAGMENT_SHADER: &str = r#"#version 300 es
precision highp float;
uniform sampler2D u_texture;
in vec2 v_uv;
out vec4 out_color;
void main() {
    vec4 base = texture(u_texture, v_uv);
    if (base.a * 255.0 < 16.0) {
        discard;
    }
    out_color = vec4(base.rgb * base.a, base.a);
}
"#;

const PRESENT_VERTEX_SHADER: &str = r#"#version 300 es
precision highp float;
void main() {
    vec2 point = vec2(float((gl_VertexID << 1) & 2), float(gl_VertexID & 2));
    gl_Position = vec4(point * 2.0 - 1.0, 0.0, 1.0);
}
"#;

const PRESENT_FRAGMENT_SHADER: &str = r#"#version 300 es
precision highp float;
precision highp int;
uniform sampler2D u_image;
uniform int u_ratio;
out vec4 out_color;
void main() {
    ivec2 source = ivec2(gl_FragCoord.xy) * u_ratio;
    vec4 color = texelFetch(u_image, source, 0);
    if (u_ratio == 2) {
        color += texelFetch(u_image, source + ivec2(1, 0), 0);
        color += texelFetch(u_image, source + ivec2(0, 1), 0);
        color += texelFetch(u_image, source + ivec2(1, 1), 0);
        color *= 0.25;
        color = floor(color * 255.0 + 0.5) / 255.0;
    }
    out_color = color;
}
"#;

#[repr(C)]
struct Vertex {
    position: [f32; 3],
    uv: [f32; 2],
    normal: [f32; 3],
}

struct DrawRange {
    node: usize,
    material: usize,
    layer: bool,
    offset: usize,
    count: GLsizei,
}

struct CachedTexture {
    texture: Arc<Texture>,
    id: GLuint,
}

#[derive(Default)]
struct ModelUniforms {
    world: GLint,
    view_projection: GLint,
    texture: GLint,
    lut: GLint,
    light_direction: GLint,
    contrast: GLint,
    brightness: GLint,
}

impl ModelUniforms {
    fn load(program: GLuint) -> Result<Self, String> {
        Ok(Self {
            world: uniform_location(program, "u_world")?,
            view_projection: uniform_location(program, "u_view_projection")?,
            texture: uniform_location(program, "u_texture")?,
            lut: uniform_location(program, "u_lut")?,
            light_direction: uniform_location(program, "u_light_direction")?,
            contrast: uniform_location(program, "u_contrast")?,
            brightness: uniform_location(program, "u_brightness")?,
        })
    }
}

#[derive(Default)]
struct NameTagUniforms {
    view_projection: GLint,
    center: GLint,
    right: GLint,
    up: GLint,
    half_width: GLint,
    half_height: GLint,
    texture: GLint,
}

impl NameTagUniforms {
    fn load(program: GLuint) -> Result<Self, String> {
        Ok(Self {
            view_projection: uniform_location(program, "u_view_projection")?,
            center: uniform_location(program, "u_center")?,
            right: uniform_location(program, "u_right")?,
            up: uniform_location(program, "u_up")?,
            half_width: uniform_location(program, "u_half_width")?,
            half_height: uniform_location(program, "u_half_height")?,
            texture: uniform_location(program, "u_texture")?,
        })
    }
}

#[derive(Default)]
pub(crate) struct GlRenderer {
    model_program: GLuint,
    present_program: GLuint,
    name_tag_program: GLuint,
    model_uniforms: ModelUniforms,
    name_tag_uniforms: NameTagUniforms,
    present_image: GLint,
    present_ratio: GLint,
    vbo: GLuint,
    ibo: GLuint,
    vao: GLuint,
    present_vao: GLuint,
    data_id: usize,
    ranges: Vec<DrawRange>,
    textures: Vec<CachedTexture>,
    lut: GLuint,
    lut_signature: Option<[u32; 4]>,
    fbo: GLuint,
    color: GLuint,
    depth: GLuint,
    target_size: (usize, usize),
    world: Vec<Option<Mat4>>,
    chain: Vec<usize>,
}

impl GlRenderer {
    pub(crate) fn new() -> Result<Self, String> {
        let mut renderer = Self::default();
        let result = renderer.initialize();
        if let Err(error) = result {
            renderer.release();
            return Err(error);
        }
        Ok(renderer)
    }

    fn initialize(&mut self) -> Result<(), String> {
        self.model_program = create_program(MODEL_VERTEX_SHADER, MODEL_FRAGMENT_SHADER)?;
        self.model_uniforms = ModelUniforms::load(self.model_program)?;
        self.present_program = create_program(PRESENT_VERTEX_SHADER, PRESENT_FRAGMENT_SHADER)?;
        self.present_image = uniform_location(self.present_program, "u_image")?;
        self.present_ratio = uniform_location(self.present_program, "u_ratio")?;
        self.name_tag_program = create_program(NAME_TAG_VERTEX_SHADER, NAME_TAG_FRAGMENT_SHADER)?;
        self.name_tag_uniforms = NameTagUniforms::load(self.name_tag_program)?;
        unsafe {
            glGenTextures(1, &mut self.lut);
            glGenVertexArrays(1, &mut self.present_vao);
        }
        if self.lut == 0 || self.present_vao == 0 {
            return Err("Failed to create OpenGL LUT or present VAO.".into());
        }
        unsafe {
            glActiveTexture(GL_TEXTURE1);
            glBindTexture(GL_TEXTURE_2D, self.lut);
            configure_texture();
        }
        check_gl("OpenGL initialization")
    }

    #[allow(clippy::too_many_arguments)]
    pub(crate) fn render(
        &mut self,
        skeleton: &Skeleton,
        textures: &[Option<Arc<Texture>>],
        light: &Lighting,
        outer_layer: bool,
        width: usize,
        height: usize,
        camera_distance: f32,
        camera_target_y_offset: f32,
        super_sample: f32,
        name_tag: Option<&Arc<Texture>>,
    ) -> Result<(), String> {
        let ratio = if super_sample == 1. {
            1
        } else if super_sample == 2. {
            2
        } else {
            return Err(format!(
                "OpenGL rendering supports super_sample 1 or 2, got {super_sample}."
            ));
        };
        let output_width = gl_dimension(width, "width")?;
        let output_height = gl_dimension(height, "height")?;
        // 与 CPU render_impl 使用同一取整规则，禁止隐式更换倍率。
        let fw = ((width as f32 * super_sample).round() as usize).max(1);
        let fh = ((height as f32 * super_sample).round() as usize).max(1);
        let target_width = gl_dimension(fw, "internal width")?;
        let target_height = gl_dimension(fh, "internal height")?;

        let data = skeleton.model.as_ref();
        let data_id = Arc::as_ptr(&skeleton.model) as usize;
        if self.data_id != data_id {
            self.rebuild_mesh(data)?;
            self.data_id = data_id;
        }
        self.ensure_target(fw, fh, target_width, target_height)?;
        self.sync_textures(textures, name_tag)?;
        self.sync_lighting(light)?;

        let projection = render::legacy_view_projection_with_camera(
            fw as f32,
            fh as f32,
            camera_distance,
            camera_target_y_offset,
        );
        unsafe {
            glBindFramebuffer(GL_FRAMEBUFFER, self.fbo);
            glViewport(0, 0, target_width, target_height);
            glDisable(GL_DITHER);
            glDisable(GL_SCISSOR_TEST);
            glDisable(GL_STENCIL_TEST);
            glDisable(GL_POLYGON_OFFSET_FILL);
            glColorMask(GL_TRUE, GL_TRUE, GL_TRUE, GL_TRUE);
            glDepthMask(GL_TRUE);
            glClearColor(0., 0., 0., 0.);
            glClearDepthf(1.);
            glClear(GL_COLOR_BUFFER_BIT | GL_DEPTH_BUFFER_BIT);
            glEnable(GL_DEPTH_TEST);
            glDepthFunc(GL_LESS);
            glDepthMask(GL_TRUE);
            glEnable(GL_BLEND);
            glBlendEquation(GL_FUNC_ADD);
            glBlendFunc(GL_ONE, GL_ONE_MINUS_SRC_ALPHA);
            glFrontFace(GL_CCW);
            glCullFace(GL_BACK);
            glUseProgram(self.model_program);
            glBindVertexArray(self.vao);
            glUniform1i(self.model_uniforms.texture, 0);
            glUniform1i(self.model_uniforms.lut, 1);
            glActiveTexture(GL_TEXTURE1);
            glBindTexture(GL_TEXTURE_2D, self.lut);
            let direction = light.direction();
            glUniform3f(
                self.model_uniforms.light_direction,
                direction.x,
                direction.y,
                direction.z,
            );
            glUniform1f(self.model_uniforms.contrast, light.contrast());
            glUniform1f(self.model_uniforms.brightness, light.brightness());
            let values = projection.to_cols_array();
            glUniformMatrix4fv(
                self.model_uniforms.view_projection,
                1,
                GL_FALSE,
                values.as_ptr(),
            );
        }

        self.world.clear();
        self.world.resize(data.nodes.len(), None);
        self.chain.clear();
        let global = render::global_transform(skeleton);
        for range in &self.ranges {
            if range.layer && !outer_layer {
                continue;
            }
            let Some(texture) = textures.get(range.material).and_then(Option::as_ref) else {
                continue;
            };
            let texture_id = self.texture_id(texture).ok_or_else(|| {
                "OpenGL texture cache is missing an active model texture.".to_string()
            })?;
            let world = render::node_world(
                data,
                skeleton,
                global,
                range.node,
                &mut self.world,
                &mut self.chain,
            );
            unsafe {
                if range.layer {
                    glDisable(GL_CULL_FACE);
                } else {
                    glEnable(GL_CULL_FACE);
                }
                glActiveTexture(GL_TEXTURE0);
                glBindTexture(GL_TEXTURE_2D, texture_id);
                let values = world.to_cols_array();
                glUniformMatrix4fv(self.model_uniforms.world, 1, GL_FALSE, values.as_ptr());
                glDrawElements(
                    GL_TRIANGLES,
                    range.count,
                    GL_UNSIGNED_INT,
                    range.offset as *const c_void,
                );
            }
        }
        check_gl("OpenGL model draw")?;

        if let Some(texture) = name_tag {
            let view = render::legacy_basis_with_camera(
                Vec2::new(fw as f32, fh as f32),
                camera_distance,
                camera_target_y_offset,
            );
            if let Some(board) =
                crate::name_tag::billboard(data, skeleton, texture, outer_layer, &view)
            {
                let texture_id = self.texture_id(texture).ok_or_else(|| {
                    "OpenGL texture cache is missing the NameTag texture.".to_string()
                })?;
                unsafe {
                    glUseProgram(self.name_tag_program);
                    glBindVertexArray(self.present_vao);
                    glDisable(GL_CULL_FACE);
                    glEnable(GL_DEPTH_TEST);
                    glDepthMask(GL_TRUE);
                    glEnable(GL_BLEND);
                    glActiveTexture(GL_TEXTURE0);
                    glBindTexture(GL_TEXTURE_2D, texture_id);
                    glUniform1i(self.name_tag_uniforms.texture, 0);
                    glUniform3f(
                        self.name_tag_uniforms.center,
                        board.center.x,
                        board.center.y,
                        board.center.z,
                    );
                    glUniform3f(
                        self.name_tag_uniforms.right,
                        board.right.x,
                        board.right.y,
                        board.right.z,
                    );
                    glUniform3f(
                        self.name_tag_uniforms.up,
                        board.up.x,
                        board.up.y,
                        board.up.z,
                    );
                    glUniform1f(self.name_tag_uniforms.half_width, board.half_width);
                    glUniform1f(self.name_tag_uniforms.half_height, board.half_height);
                    let values = projection.to_cols_array();
                    glUniformMatrix4fv(
                        self.name_tag_uniforms.view_projection,
                        1,
                        GL_FALSE,
                        values.as_ptr(),
                    );
                    glDrawArrays(GL_TRIANGLES, 0, 6);
                }
                check_gl("OpenGL NameTag draw")?;
            }
        }

        unsafe {
            glBindFramebuffer(GL_FRAMEBUFFER, 0);
            glViewport(0, 0, output_width, output_height);
            glDisable(GL_DEPTH_TEST);
            glDisable(GL_CULL_FACE);
            glDisable(GL_BLEND);
            glDisable(GL_DITHER);
            glDepthMask(GL_FALSE);
            glClearColor(0., 0., 0., 0.);
            glClear(GL_COLOR_BUFFER_BIT);
            glUseProgram(self.present_program);
            glBindVertexArray(self.present_vao);
            glActiveTexture(GL_TEXTURE0);
            glBindTexture(GL_TEXTURE_2D, self.color);
            glUniform1i(self.present_image, 0);
            glUniform1i(self.present_ratio, ratio);
            glDrawArrays(GL_TRIANGLES, 0, 3);
        }
        check_gl("OpenGL present")
    }

    fn rebuild_mesh(&mut self, data: &ModelData) -> Result<(), String> {
        let mut vertices = Vec::new();
        let mut indices = Vec::new();
        let mut ranges = Vec::with_capacity(data.draw_list.len());
        for item in &data.draw_list {
            let primitive = data.primitive(item);
            let base = u32::try_from(vertices.len())
                .map_err(|_| "OpenGL mesh has too many vertices.".to_string())?;
            let first = indices.len();
            vertices.extend((0..primitive.positions.len()).map(|index| Vertex {
                position: primitive.positions[index],
                uv: primitive.uvs[index],
                normal: primitive.normals[index],
            }));
            for &index in &primitive.indices {
                let index = base
                    .checked_add(index)
                    .ok_or_else(|| "OpenGL mesh index overflow.".to_string())?;
                if index as usize >= vertices.len() {
                    return Err("OpenGL mesh index is out of bounds.".into());
                }
                indices.push(index);
            }
            ranges.push(DrawRange {
                node: item.node,
                material: item.material,
                layer: item.layer,
                offset: first * std::mem::size_of::<u32>(),
                count: GLsizei::try_from(indices.len() - first)
                    .map_err(|_| "OpenGL draw range is too large.".to_string())?,
            });
        }
        if vertices.is_empty() || indices.is_empty() {
            return Err("OpenGL model has no triangles.".into());
        }
        let vertex_bytes = GLsizeiptr::try_from(std::mem::size_of_val(vertices.as_slice()))
            .map_err(|_| "OpenGL vertex buffer is too large.".to_string())?;
        let index_bytes = GLsizeiptr::try_from(std::mem::size_of_val(indices.as_slice()))
            .map_err(|_| "OpenGL index buffer is too large.".to_string())?;

        self.delete_mesh();
        unsafe {
            glGenBuffers(1, &mut self.vbo);
            glGenBuffers(1, &mut self.ibo);
            glGenVertexArrays(1, &mut self.vao);
        }
        if self.vbo == 0 || self.ibo == 0 || self.vao == 0 {
            self.delete_mesh();
            return Err("Failed to create OpenGL mesh objects.".into());
        }
        let result = unsafe {
            glBindVertexArray(self.vao);
            glBindBuffer(GL_ARRAY_BUFFER, self.vbo);
            glBufferData(
                GL_ARRAY_BUFFER,
                vertex_bytes,
                vertices.as_ptr().cast(),
                GL_STATIC_DRAW,
            );
            glBindBuffer(GL_ELEMENT_ARRAY_BUFFER, self.ibo);
            glBufferData(
                GL_ELEMENT_ARRAY_BUFFER,
                index_bytes,
                indices.as_ptr().cast(),
                GL_STATIC_DRAW,
            );
            let stride = GLsizei::try_from(std::mem::size_of::<Vertex>()).unwrap();
            glEnableVertexAttribArray(0);
            glVertexAttribPointer(0, 3, GL_FLOAT, GL_FALSE, stride, std::ptr::null());
            glEnableVertexAttribArray(1);
            glVertexAttribPointer(1, 2, GL_FLOAT, GL_FALSE, stride, 12usize as *const c_void);
            glEnableVertexAttribArray(2);
            glVertexAttribPointer(2, 3, GL_FLOAT, GL_FALSE, stride, 20usize as *const c_void);
            check_gl("OpenGL mesh upload")
        };
        if let Err(error) = result {
            self.delete_mesh();
            return Err(error);
        }
        self.ranges = ranges;
        Ok(())
    }

    fn ensure_target(
        &mut self,
        width: usize,
        height: usize,
        gl_width: GLsizei,
        gl_height: GLsizei,
    ) -> Result<(), String> {
        if self.fbo == 0 {
            unsafe {
                glGenFramebuffers(1, &mut self.fbo);
                glGenTextures(1, &mut self.color);
                glGenRenderbuffers(1, &mut self.depth);
            }
            if self.fbo == 0 || self.color == 0 || self.depth == 0 {
                self.release_target();
                return Err("Failed to create OpenGL framebuffer objects.".into());
            }
        }
        if self.target_size == (width, height) {
            return Ok(());
        }
        self.target_size = (0, 0);
        unsafe {
            glActiveTexture(GL_TEXTURE0);
            glBindTexture(GL_TEXTURE_2D, self.color);
            configure_texture();
            glTexImage2D(
                GL_TEXTURE_2D,
                0,
                GL_RGBA8,
                gl_width,
                gl_height,
                0,
                GL_RGBA,
                GL_UNSIGNED_BYTE,
                std::ptr::null(),
            );
            glBindRenderbuffer(GL_RENDERBUFFER, self.depth);
            glRenderbufferStorage(GL_RENDERBUFFER, GL_DEPTH_COMPONENT24, gl_width, gl_height);
            glBindFramebuffer(GL_FRAMEBUFFER, self.fbo);
            glFramebufferTexture2D(
                GL_FRAMEBUFFER,
                GL_COLOR_ATTACHMENT0,
                GL_TEXTURE_2D,
                self.color,
                0,
            );
            glFramebufferRenderbuffer(
                GL_FRAMEBUFFER,
                GL_DEPTH_ATTACHMENT,
                GL_RENDERBUFFER,
                self.depth,
            );
        }
        check_gl("OpenGL framebuffer allocation")?;
        let status = unsafe { glCheckFramebufferStatus(GL_FRAMEBUFFER) };
        if status != GL_FRAMEBUFFER_COMPLETE {
            return Err(format!("OpenGL framebuffer is incomplete: 0x{status:04X}."));
        }
        self.target_size = (width, height);
        Ok(())
    }

    fn sync_textures(
        &mut self,
        textures: &[Option<Arc<Texture>>],
        name_tag: Option<&Arc<Texture>>,
    ) -> Result<(), String> {
        let mut desired: Vec<Arc<Texture>> = Vec::new();
        for texture in textures.iter().flatten().chain(name_tag.into_iter()) {
            if !desired.iter().any(|old| Arc::ptr_eq(old, texture)) {
                desired.push(Arc::clone(texture));
            }
        }
        let mut kept = Vec::with_capacity(self.textures.len());
        for cached in self.textures.drain(..) {
            if desired
                .iter()
                .any(|texture| Arc::ptr_eq(texture, &cached.texture))
            {
                kept.push(cached);
            } else {
                unsafe { glDeleteTextures(1, &cached.id) };
            }
        }
        self.textures = kept;
        for texture in desired {
            if !self
                .textures
                .iter()
                .any(|cached| Arc::ptr_eq(&cached.texture, &texture))
            {
                let id = upload_texture(&texture)?;
                self.textures.push(CachedTexture { texture, id });
            }
        }
        Ok(())
    }

    fn texture_id(&self, texture: &Arc<Texture>) -> Option<GLuint> {
        self.textures
            .iter()
            .find(|cached| Arc::ptr_eq(&cached.texture, texture))
            .map(|cached| cached.id)
    }

    fn sync_lighting(&mut self, light: &Lighting) -> Result<(), String> {
        let signature = light.signature();
        if self.lut_signature == Some(signature) {
            return Ok(());
        }
        let levels = light.levels();
        if levels.len() != LIGHT_LEVELS {
            return Err(format!(
                "OpenGL lighting LUT needs {LIGHT_LEVELS} levels, got {}.",
                levels.len()
            ));
        }
        let height = GLsizei::try_from(LIGHT_LEVELS * 3).unwrap();
        unsafe {
            glActiveTexture(GL_TEXTURE1);
            glBindTexture(GL_TEXTURE_2D, self.lut);
            glPixelStorei(GL_UNPACK_ALIGNMENT, 1);
            glTexImage2D(
                GL_TEXTURE_2D,
                0,
                GL_R8,
                256,
                height,
                0,
                GL_RED,
                GL_UNSIGNED_BYTE,
                levels.as_ptr().cast(),
            );
        }
        check_gl("OpenGL lighting LUT upload")?;
        self.lut_signature = Some(signature);
        Ok(())
    }

    /// 在当前线程的 EGL 上下文释放全部 GL 对象；普通 Drop 不调用 GL。
    pub(crate) fn release(&mut self) {
        self.delete_mesh();
        for cached in self.textures.drain(..) {
            unsafe { glDeleteTextures(1, &cached.id) };
        }
        unsafe {
            if self.lut != 0 {
                glDeleteTextures(1, &self.lut);
            }
            if self.present_vao != 0 {
                glDeleteVertexArrays(1, &self.present_vao);
            }
            if self.model_program != 0 {
                glDeleteProgram(self.model_program);
            }
            if self.present_program != 0 {
                glDeleteProgram(self.present_program);
            }
            if self.name_tag_program != 0 {
                glDeleteProgram(self.name_tag_program);
            }
        }
        self.lut = 0;
        self.present_vao = 0;
        self.model_program = 0;
        self.present_program = 0;
        self.name_tag_program = 0;
        self.model_uniforms = ModelUniforms::default();
        self.name_tag_uniforms = NameTagUniforms::default();
        self.present_image = 0;
        self.present_ratio = 0;
        self.lut_signature = None;
        self.world.clear();
        self.chain.clear();
        self.release_target();
    }

    fn delete_mesh(&mut self) {
        unsafe {
            if self.vbo != 0 {
                glDeleteBuffers(1, &self.vbo);
            }
            if self.ibo != 0 {
                glDeleteBuffers(1, &self.ibo);
            }
            if self.vao != 0 {
                glDeleteVertexArrays(1, &self.vao);
            }
        }
        self.vbo = 0;
        self.ibo = 0;
        self.vao = 0;
        self.data_id = 0;
        self.ranges.clear();
    }

    fn release_target(&mut self) {
        unsafe {
            if self.fbo != 0 {
                glDeleteFramebuffers(1, &self.fbo);
            }
            if self.color != 0 {
                glDeleteTextures(1, &self.color);
            }
            if self.depth != 0 {
                glDeleteRenderbuffers(1, &self.depth);
            }
        }
        self.fbo = 0;
        self.color = 0;
        self.depth = 0;
        self.target_size = (0, 0);
    }
}

fn gl_dimension(value: usize, label: &str) -> Result<GLsizei, String> {
    if value == 0 {
        return Err(format!("OpenGL {label} must be positive."));
    }
    GLsizei::try_from(value).map_err(|_| format!("OpenGL {label} is too large: {value}."))
}

unsafe fn configure_texture() {
    glTexParameteri(GL_TEXTURE_2D, GL_TEXTURE_MIN_FILTER, GL_NEAREST);
    glTexParameteri(GL_TEXTURE_2D, GL_TEXTURE_MAG_FILTER, GL_NEAREST);
    glTexParameteri(GL_TEXTURE_2D, GL_TEXTURE_WRAP_S, GL_CLAMP_TO_EDGE);
    glTexParameteri(GL_TEXTURE_2D, GL_TEXTURE_WRAP_T, GL_CLAMP_TO_EDGE);
}

fn upload_texture(texture: &Texture) -> Result<GLuint, String> {
    let width = GLsizei::try_from(texture.width)
        .map_err(|_| "OpenGL texture width is too large.".to_string())?;
    let height = GLsizei::try_from(texture.height)
        .map_err(|_| "OpenGL texture height is too large.".to_string())?;
    if width <= 0 || height <= 0 {
        return Err("OpenGL texture dimensions must be positive.".into());
    }
    let expected = (texture.width as usize)
        .checked_mul(texture.height as usize)
        .ok_or_else(|| "OpenGL texture dimensions overflow.".to_string())?;
    if texture.pixels.len() != expected {
        return Err("OpenGL texture pixel buffer has the wrong length.".into());
    }
    let mut id = 0;
    unsafe { glGenTextures(1, &mut id) };
    if id == 0 {
        return Err("Failed to create OpenGL texture.".into());
    }
    let result = unsafe {
        glActiveTexture(GL_TEXTURE0);
        glBindTexture(GL_TEXTURE_2D, id);
        configure_texture();
        glPixelStorei(GL_UNPACK_ALIGNMENT, 1);
        glTexImage2D(
            GL_TEXTURE_2D,
            0,
            GL_RGBA8,
            width,
            height,
            0,
            GL_RGBA,
            GL_UNSIGNED_BYTE,
            texture.pixels.as_ptr().cast(),
        );
        check_gl("OpenGL texture upload")
    };
    if let Err(error) = result {
        unsafe { glDeleteTextures(1, &id) };
        return Err(error);
    }
    Ok(id)
}

fn check_gl(operation: &str) -> Result<(), String> {
    let error = unsafe { glGetError() };
    if error == GL_NO_ERROR {
        Ok(())
    } else {
        Err(format!("{operation} failed with GL error 0x{error:04X}."))
    }
}

fn create_program(vertex_source: &str, fragment_source: &str) -> Result<GLuint, String> {
    let vertex = compile_shader(GL_VERTEX_SHADER, vertex_source)?;
    let fragment = match compile_shader(GL_FRAGMENT_SHADER, fragment_source) {
        Ok(shader) => shader,
        Err(error) => {
            unsafe { glDeleteShader(vertex) };
            return Err(error);
        }
    };
    let program = unsafe { glCreateProgram() };
    if program == 0 {
        unsafe {
            glDeleteShader(vertex);
            glDeleteShader(fragment);
        }
        return Err("glCreateProgram failed.".into());
    }
    unsafe {
        glAttachShader(program, vertex);
        glAttachShader(program, fragment);
        glLinkProgram(program);
        glDeleteShader(vertex);
        glDeleteShader(fragment);
    }
    let mut linked = 0;
    unsafe { glGetProgramiv(program, GL_LINK_STATUS, &mut linked) };
    if linked == 0 {
        let log = program_log(program);
        unsafe { glDeleteProgram(program) };
        return Err(format!("OpenGL program link failed: {log}"));
    }
    if let Err(error) = check_gl("OpenGL program link") {
        unsafe { glDeleteProgram(program) };
        return Err(error);
    }
    Ok(program)
}

fn compile_shader(kind: GLenum, source: &str) -> Result<GLuint, String> {
    let shader = unsafe { glCreateShader(kind) };
    if shader == 0 {
        return Err("glCreateShader failed.".into());
    }
    let pointer = source.as_ptr().cast::<c_char>();
    let length = GLint::try_from(source.len()).unwrap();
    unsafe {
        glShaderSource(shader, 1, &pointer, &length);
        glCompileShader(shader);
    }
    let mut compiled = 0;
    unsafe { glGetShaderiv(shader, GL_COMPILE_STATUS, &mut compiled) };
    if compiled == 0 {
        let log = shader_log(shader);
        unsafe { glDeleteShader(shader) };
        return Err(format!("OpenGL shader compilation failed: {log}"));
    }
    if let Err(error) = check_gl("OpenGL shader compilation") {
        unsafe { glDeleteShader(shader) };
        return Err(error);
    }
    Ok(shader)
}

fn shader_log(shader: GLuint) -> String {
    let mut length = 0;
    unsafe { glGetShaderiv(shader, GL_INFO_LOG_LENGTH, &mut length) };
    if length <= 1 {
        return String::new();
    }
    let mut buffer = vec![0u8; length as usize];
    let mut written = 0;
    unsafe {
        glGetShaderInfoLog(
            shader,
            length,
            &mut written,
            buffer.as_mut_ptr().cast::<c_char>(),
        );
    }
    buffer.truncate(written.max(0) as usize);
    String::from_utf8_lossy(&buffer).trim().to_string()
}

fn program_log(program: GLuint) -> String {
    let mut length = 0;
    unsafe { glGetProgramiv(program, GL_INFO_LOG_LENGTH, &mut length) };
    if length <= 1 {
        return String::new();
    }
    let mut buffer = vec![0u8; length as usize];
    let mut written = 0;
    unsafe {
        glGetProgramInfoLog(
            program,
            length,
            &mut written,
            buffer.as_mut_ptr().cast::<c_char>(),
        );
    }
    buffer.truncate(written.max(0) as usize);
    String::from_utf8_lossy(&buffer).trim().to_string()
}

fn uniform_location(program: GLuint, name: &str) -> Result<GLint, String> {
    let name = CString::new(name).unwrap();
    let location = unsafe { glGetUniformLocation(program, name.as_ptr()) };
    if location < 0 {
        Err(format!(
            "OpenGL uniform {:?} was not found.",
            name.to_string_lossy()
        ))
    } else {
        Ok(location)
    }
}
