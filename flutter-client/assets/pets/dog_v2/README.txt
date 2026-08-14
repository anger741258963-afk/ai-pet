dog_flutter_assets2
===================

用途
----
VirtualAIPet 狗角色 V2（“二白”方向）的 Flutter / Rive 动画生产资产包。

设计锁定
--------
- 一只立耳 + 一只折耳：必须保留。
- 暖灰 / 奶油白毛色。
- 棕色眼睛。
- 默认表情：温柔、中性、略好奇。
- 蓝色领巾为独立可选配饰，不应焊死在 body。
- 不把角色改回超大眼、永久笑脸或具体真实犬种。

文件
----
reference_*.png         标准角色参考
expression_*.png        表情参考
expression_sheet.png    表情总表
pose_sheet.png          动作参考
body/head/...png        透明分层参考资产
manifest.json           图层、pivot、角色约束
animation_spec.json     动画建议

注意
----
这些资产来自统一角色设定的生成式美术生产稿，PNG 均为透明 RGBA。
在最终 Rive Rig 之前，请用 reference_full_character.png 做一次像素级装配校准，
尤其是 head/ears/eyes/paws/tail 的 pivot 与遮挡顺序。

推荐图层顺序（后 -> 前）
-------------------------
tail
body
paw_back_left
paw_back_right
bandana
head
ear_left
ear_right
eye_left
eye_right
pupil_left
pupil_right
eyelid_left
eyelid_right
eyebrow_left
eyebrow_right
mouth_*
paw_front_left
paw_front_right
