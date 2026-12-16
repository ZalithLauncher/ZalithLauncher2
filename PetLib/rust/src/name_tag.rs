//! 跟随头部关节的无光照纹理公告板。

use std::sync::Arc;

use glam::{Vec2, Vec3};

use crate::model::ModelData;
use crate::pose::Skeleton;
use crate::render::{self, Tri, ViewBasis};
use crate::skin::Texture;

const HEAD_TOP: f32 = 8.;
const NAME_TAG_OFFSET: f32 = 8.;
const NAME_TAG_HEIGHT: f32 = 4.;

#[derive(Clone, Copy, Debug)]
pub(crate) struct Billboard {
    pub(crate) center: Vec3,
    pub(crate) right: Vec3,
    pub(crate) up: Vec3,
    pub(crate) half_width: f32,
    pub(crate) half_height: f32,
}

impl Billboard {
    fn new(anchor: Vec3, right: Vec3, up: Vec3, aspect: f32) -> Self {
        let half_height = NAME_TAG_HEIGHT * 0.5;
        Self {
            center: anchor,
            right,
            up,
            half_width: half_height * aspect,
            half_height,
        }
    }

    /// 左上、左下、右上、右下；UV 原点在纹理左上角。
    pub(crate) fn vertices(self) -> [(Vec3, Vec2); 4] {
        let x = self.right * self.half_width;
        let y = self.up * self.half_height;
        [
            (self.center - x + y, Vec2::ZERO),
            (self.center - x - y, Vec2::new(0., 1.)),
            (self.center + x + y, Vec2::new(1., 0.)),
            (self.center + x - y, Vec2::ONE),
        ]
    }
}

/// 取实时头部与帽层网格顶点的较高者，再上移半格（8 模型像素）。
pub(crate) fn head_anchor(
    data: &ModelData,
    skeleton: &Skeleton,
    outer_layer: bool,
) -> Option<Vec3> {
    let head = data.joint("Head")?;
    let global = render::global_transform(skeleton);
    let mut world = vec![None; data.nodes.len()];
    let mut chain = Vec::new();
    let mut anchor = render::node_world(data, skeleton, global, head, &mut world, &mut chain)
        .transform_point3(Vec3::Y * HEAD_TOP);
    for item in &data.draw_list {
        let name = data.nodes[item.node].name.as_deref();
        if name != Some("Head_2") && (name != Some("Hat_Layer") || !outer_layer) {
            continue;
        }
        let local_top = item.center + Vec3::Y * (item.extents.y * 0.5);
        let top = render::node_world(data, skeleton, global, item.node, &mut world, &mut chain)
            .transform_point3(local_top);
        if top.y > anchor.y {
            anchor = top;
        }
    }
    Some(anchor + Vec3::Y * NAME_TAG_OFFSET)
}

pub(crate) fn billboard(
    data: &ModelData,
    skeleton: &Skeleton,
    texture: &Texture,
    outer_layer: bool,
    view: &ViewBasis,
) -> Option<Billboard> {
    if texture.width == 0 || texture.height == 0 {
        return None;
    }
    let anchor = head_anchor(data, skeleton, outer_layer)?;
    Some(Billboard::new(
        anchor,
        view.right(),
        view.up(),
        texture.width as f32 / texture.height as f32,
    ))
}

/// 在距离 1 的视图基上测量四角，求公告板完全进入视图所需的距离。
pub(crate) fn required_distance(
    data: &ModelData,
    skeleton: &Skeleton,
    texture: &Texture,
    outer_layer: bool,
    view: &ViewBasis,
) -> Option<f32> {
    let size = view.size();
    let ax = size.x * 0.5;
    let ay = size.y * 0.5;
    if !size.is_finite() || ax <= 0. || ay <= 0. {
        return None;
    }
    let board = billboard(data, skeleton, texture, outer_layer, view)?;
    let mut min = Vec2::splat(f32::INFINITY);
    let mut max = Vec2::splat(f32::NEG_INFINITY);
    for (vertex, _) in board.vertices() {
        let point = view.project_view(vertex).0.truncate();
        if !point.is_finite() {
            return None;
        }
        min = min.min(point);
        max = max.max(point);
    }
    // 正交投影的屏幕偏移随 1/d 缩放；只有正比值构成收缩约束。
    let constraints = [
        (ax - min.x) / ax,
        (max.x - ax) / ax,
        (ay - min.y) / ay,
        (max.y - ay) / ay,
    ];
    let mut required: f32 = 0.;
    for distance in constraints {
        if distance.is_finite() && distance > 0. {
            required = required.max(distance);
        }
    }
    Some(required)
}

/// 把公告板作为无拾取、无光照的两个三角形追加到 CPU 帧。
pub(crate) fn collect(
    skeleton: &Skeleton,
    texture: &Arc<Texture>,
    outer_layer: bool,
    view: &ViewBasis,
    table: &mut Vec<Arc<Texture>>,
    out: &mut Vec<Tri>,
) {
    let Some(board) = billboard(&skeleton.model, skeleton, texture, outer_layer, view) else {
        return;
    };
    let slot = table.len() as u32;
    table.push(Arc::clone(texture));
    let vertices = board.vertices().map(|(position, uv)| {
        (
            view.project_view(position).0,
            Vec2::new(uv.x * texture.width as f32, uv.y * texture.height as f32),
        )
    });
    for indices in [[0, 1, 2], [2, 1, 3]] {
        out.push(Tri {
            p: indices.map(|index| vertices[index].0),
            w: [0.; 3],
            uv: indices.map(|index| vertices[index].1),
            shade: 1.,
            tex: slot,
            instance: 0,
            unlit: true,
        });
    }
}

#[cfg(test)]
mod tests {
    use super::*;
    use crate::model::builtin_data;
    use crate::skin::ArmModel;

    #[test]
    fn billboard_uses_camera_plane_and_texture_aspect() {
        let board = Billboard::new(Vec3::new(1., 2., 3.), Vec3::X, Vec3::Z, 5.);
        let vertices = board.vertices();
        assert_eq!(board.half_height, 2.);
        assert_eq!(board.half_width, 10.);
        assert!(vertices[0].0.abs_diff_eq(Vec3::new(-9., 2., 5.), 1e-6));
        assert!(vertices[1].0.abs_diff_eq(Vec3::new(-9., 2., 1.), 1e-6));
        assert_eq!(vertices[0].1, Vec2::ZERO);
        assert_eq!(vertices[3].1, Vec2::ONE);
    }

    #[test]
    fn head_anchor_is_half_block_above_head_top() {
        let data = builtin_data(ArmModel::Classic).unwrap();
        let skeleton = Skeleton::new(data);
        let anchor = head_anchor(&skeleton.model, &skeleton, false).unwrap();
        assert!((anchor.y - 40.).abs() < 1e-4, "anchor = {anchor:?}");
    }

    #[test]
    fn head_anchor_tracks_live_head_pose() {
        let data = builtin_data(ArmModel::Classic).unwrap();
        let mut skeleton = Skeleton::new(data);
        skeleton.update(Vec2::splat(100.), 0., 0.);
        let before = head_anchor(&skeleton.model, &skeleton, true).unwrap();
        let head = skeleton.model.joint("Head").unwrap();
        skeleton.rotations[head] = glam::Quat::from_rotation_x(0.4);
        let after = head_anchor(&skeleton.model, &skeleton, true).unwrap();
        assert!(!before.abs_diff_eq(after, 0.01));
        assert!((after.y - before.y).abs() > 0.01);
    }

    #[test]
    fn missing_head_disables_name_tag() {
        let data = crate::model::cached(&crate::gltf::test_fixture::prop_glb()).unwrap();
        let skeleton = Skeleton::new(data);
        assert!(head_anchor(&skeleton.model, &skeleton, true).is_none());
    }

    #[test]
    fn head_anchor_applies_global_yaw_once() {
        let data = builtin_data(ArmModel::Classic).unwrap();
        let mut skeleton = Skeleton::new(data);
        skeleton.set_yaw_target(1.2);
        skeleton.update(Vec2::splat(100.), 0., 1.);
        let anchor = head_anchor(&skeleton.model, &skeleton, true).unwrap();
        let global = render::global_transform(&skeleton);
        let head = skeleton.model.joint("Head").unwrap();
        let mut world = vec![None; skeleton.model.nodes.len()];
        let mut chain = Vec::new();
        let head_world = render::node_world(
            &skeleton.model,
            &skeleton,
            glam::Mat4::IDENTITY,
            head,
            &mut world,
            &mut chain,
        );
        let local_top = head_world.transform_point3(Vec3::Y * HEAD_TOP);
        let expected = global.transform_point3(local_top) + Vec3::Y * NAME_TAG_OFFSET;
        assert!(anchor.abs_diff_eq(expected, 0.5));
    }
}
