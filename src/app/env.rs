use std::fs;
use std::time::Duration;

#[cfg(test)]
mod tests;

/// Reads settings from environment variables.
///
/// Each variable `NAME` can also be given as `NAME_FILE`, the path of a file holding the value, so that Docker and
/// Kubernetes secrets can be used. A variable set to blank text counts as not set.
pub struct Env<'a> {
    lookup: &'a dyn Fn(&str) -> Option<String>,
}

impl<'a> Env<'a> {
    pub fn new(lookup: &'a dyn Fn(&str) -> Option<String>) -> Self {
        Self { lookup }
    }

    pub fn optional(&self, name: &str) -> Result<Option<String>, String> {
        let file_name = format!("{name}_FILE");
        match (self.variable(name), self.variable(&file_name)) {
            (Some(_), Some(_)) => Err(format!("Set either '{name}' or '{file_name}', not both.")),
            (None, Some(path)) => read_file(&file_name, &path).map(not_blank),
            (value, None) => Ok(value),
        }
    }

    pub fn required(&self, name: &str) -> Result<String, String> {
        self.optional(name)?.ok_or_else(|| format!("'{name}' is required."))
    }

    pub fn text(&self, name: &str, default: &str) -> Result<String, String> {
        Ok(self.optional(name)?.unwrap_or_else(|| {
            log::info!("'{name}' not set, using default of '{default}'.");
            default.into()
        }))
    }

    pub fn seconds(&self, name: &str, default: u64) -> Result<Duration, String> {
        let Some(value) = self.optional(name)? else {
            log::info!("'{name}' not set, using default of {default} seconds.");
            return Ok(Duration::from_secs(default));
        };
        match value.parse() {
            Ok(seconds @ 1..) => Ok(Duration::from_secs(seconds)),
            _ => Err(format!("'{name}' must be a positive whole number of seconds, got: {value}")),
        }
    }

    /// Reads a comma-separated list, skipping empty entries.
    pub fn required_list(&self, name: &str) -> Result<Vec<String>, String> {
        parse_list(name, &self.required(name)?)
    }

    pub fn list(&self, name: &str, default: &[&str]) -> Result<Vec<String>, String> {
        match self.optional(name)? {
            Some(value) => parse_list(name, &value),
            None => {
                log::info!("'{name}' not set, using default of '{}'.", default.join(", "));
                Ok(default.iter().map(|entry| entry.to_string()).collect())
            }
        }
    }

    fn variable(&self, name: &str) -> Option<String> {
        (self.lookup)(name).and_then(not_blank)
    }
}

pub fn read_file(name: &str, path: &str) -> Result<String, String> {
    fs::read_to_string(path).map_err(|error| format!("Could not read the file '{path}' set in '{name}': {error}"))
}

fn not_blank(value: String) -> Option<String> {
    let value = value.trim();
    (!value.is_empty()).then(|| value.into())
}

fn parse_list(name: &str, value: &str) -> Result<Vec<String>, String> {
    let entries: Vec<String> =
        value.split(',').map(str::trim).filter(|entry| !entry.is_empty()).map(Into::into).collect();
    if entries.is_empty() {
        return Err(format!("'{name}' must have at least one entry."));
    }
    Ok(entries)
}
