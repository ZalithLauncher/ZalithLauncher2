//! PetLib 渲染核心：皮肤玩家模型的软件光栅化预览与场景渲染。

#[cfg(target_os = "android")]
mod android_gl;
pub mod animation;
pub mod api;
mod clip;
mod gltf;
pub mod lighting;
mod model;
mod name_tag;
mod pool;
pub mod pose;
pub mod render;
pub mod scene;
pub mod skin;

#[cfg(target_os = "android")]
mod jni;
