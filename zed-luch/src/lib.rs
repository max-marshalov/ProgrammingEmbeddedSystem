use std::path::PathBuf;

use zed_extension_api::{self as zed, Command, Extension, Result, Worktree};

struct LuchExtension;

impl Extension for LuchExtension {
    fn new() -> Self {
        Self
    }

    fn language_server_command(
        &mut self,
        _language_server_id: &zed::LanguageServerId,
        worktree: &Worktree,
    ) -> Result<Command> {
        let node = worktree
            .which("node")
            .ok_or_else(|| "node was not found on PATH; install Node.js for the Luch LSP".to_string())?;

        let server = PathBuf::from(worktree.root_path())
            .join("zed-luch")
            .join("server")
            .join("proxy.js");

        Ok(Command {
            command: node,
            args: vec![
                server.to_string_lossy().into_owned(),
                "--stdio".to_string(),
            ],
            env: worktree.shell_env(),
        })
    }
}

zed::register_extension!(LuchExtension);
