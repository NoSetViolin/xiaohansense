# Criticals

Minecraft 26.4 的服务端每个游戏 tick 只接受一个带位置的玩家移动包。同一 tick 再收到一个带位置的包时，服务端会用 `multiplayer.disconnect.invalid_player_movement` 断开连接。Velocity 会转发后端发出的断开原因。

Criticals 默认的 Packet 模式及两个旧 NCP 模式原先会在一次攻击中连发多条位置包。Mace Smash 也会连发位置包。这些伪造位置包无法通过 26.4 服务端的移动校验。

现在 Packet、UpdatedNCP 和 OldNCP 保留各自的位置偏移序列，每个客户端 tick 最多发送一条带位置的伪造移动包。发送伪造位置的 tick 会屏蔽原版同 tick 的带位置移动包，避免两者叠加。攻击与挥手包在该模式的最后一个伪造位置包之后发送。Packet 和 UpdatedNCP 分两 tick 发送，OldNCP 和 Mace 序列分三 tick 发送。

Jump 和 MiniJump 仍按原方式工作。该方案保留伪造位置的行为，不能保证所有服务器的反作弊都会接受这些数据。

附带的本地存档日志记录了“收到非法移动数据包”后断开连接。修复依据 26.4.1 服务端每 tick 只允许一条带位置移动包的校验，以及 Criticals 的发包路径。
